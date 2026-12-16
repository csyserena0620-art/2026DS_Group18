package com.group18.band.related;

import com.group18.band.crawler.Crawler;
import com.group18.band.crawler.UrlNormalizer;
import com.group18.band.model.CrawlResult;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * 同時讀取多個外部頁面，並快取結果（超過 TTL 才重新讀取）。
 *
 * <p>Crawler 與它底下的 HTTP 連線一次只能處理一個請求，所以這裡準備一組彼此獨立的 Crawler，
 * 每個頁面借一個來用、用完歸還；同時讀取的頁面數量不會超過 Crawler 的數量。
 *
 * <p>讀取失敗的頁面 {@link #FAILURE_MEMORY} 內不重試，避免每次搜尋都重新等同一個連不上的網站。
 * 時間到時已經讀到的頁面（例如主頁讀完、子頁還沒讀完）照樣回傳，但不快取，下次再讀完整。
 *
 * <p>為了不對單一網站造成負擔，同一個網站（host）同時最多 maxPerHost 個頁面在讀取，其餘排隊等候。
 */
public final class ParallelPageLoader implements PageLoader {

    private record Cached(CrawlResult result, long fetchedAtNanos) {
    }

    /** 記住失敗多久；比快取時間短，網站恢復後很快就能再讀到。 */
    static final Duration FAILURE_MEMORY = Duration.ofMinutes(10);

    /** 逾時中斷後，最多再等這麼久讓爬蟲交回已讀到的頁面。 */
    private static final Duration INTERRUPT_GRACE = Duration.ofMillis(500);

    private final BlockingQueue<Crawler> crawlers;
    private final long ttlNanos;
    private final LongSupplier nanoTime;
    private final Duration timeLimit;
    private final int maxPerHost;
    private final Map<String, Cached> cache = new ConcurrentHashMap<>();
    private final Map<String, Long> failedAtNanos = new ConcurrentHashMap<>();
    private final Map<String, Semaphore> hostSlots = new ConcurrentHashMap<>();

    /**
     * 不限時、不限制每個網站的同時讀取數。
     *
     * @param crawlerFactory 建立一個 Crawler（可以只讀單一頁，也可以往下爬子頁）
     * @param parallelism    同時讀取的頁面數量（也是 Crawler 的數量）
     */
    public ParallelPageLoader(Supplier<Crawler> crawlerFactory, int parallelism, Duration cacheTtl) {
        this(crawlerFactory, parallelism, cacheTtl, System::nanoTime, null, Integer.MAX_VALUE);
    }

    /**
     * @param timeLimit  一次 loadAll 最多等多久；時間到還沒讀完的頁面中斷讀取、當成讀不到。null 表示不限時
     * @param maxPerHost 同一個網站同時最多讀幾個頁面
     */
    public ParallelPageLoader(Supplier<Crawler> crawlerFactory, int parallelism, Duration cacheTtl,
                              Duration timeLimit, int maxPerHost) {
        this(crawlerFactory, parallelism, cacheTtl, System::nanoTime, timeLimit, maxPerHost);
    }

    ParallelPageLoader(Supplier<Crawler> crawlerFactory, int parallelism, Duration cacheTtl, LongSupplier nanoTime) {
        this(crawlerFactory, parallelism, cacheTtl, nanoTime, null, Integer.MAX_VALUE);
    }

    ParallelPageLoader(Supplier<Crawler> crawlerFactory, int parallelism, Duration cacheTtl, LongSupplier nanoTime,
                       Duration timeLimit, int maxPerHost) {
        int size = Math.max(1, parallelism);
        crawlers = new ArrayBlockingQueue<>(size);
        for (int i = 0; i < size; i++) {
            crawlers.add(crawlerFactory.get());
        }
        ttlNanos = cacheTtl.toNanos();
        this.nanoTime = nanoTime;
        this.timeLimit = timeLimit;
        this.maxPerHost = Math.max(1, maxPerHost);
    }

    @Override
    public List<CrawlResult> loadAll(List<String> urls) {
        // 各頁讀到的結果；逾時被中斷的頁面，Crawler 會把已經讀到的部分留在這裡
        AtomicReferenceArray<CrawlResult> loaded = new AtomicReferenceArray<>(urls.size());
        List<Thread> threads = new ArrayList<>(urls.size());
        for (int i = 0; i < urls.size(); i++) {
            int index = i;
            threads.add(Thread.startVirtualThread(() -> {
                try {
                    loaded.set(index, load(urls.get(index)));
                } catch (InterruptedException | RuntimeException e) {
                    // 單一頁面失敗或還沒輪到就逾時：當成讀不到
                }
            }));
        }
        try {
            if (!joinAll(threads, timeLimit)) {
                threads.forEach(Thread::interrupt);
                // 被中斷的爬蟲需要一點時間交回已經讀到的頁面
                joinAll(threads, INTERRUPT_GRACE);
            }
        } catch (InterruptedException e) {
            threads.forEach(Thread::interrupt);
            Thread.currentThread().interrupt();
        }

        List<CrawlResult> results = new ArrayList<>(urls.size());
        for (int i = 0; i < urls.size(); i++) {
            CrawlResult result = loaded.get(i);
            results.add(result != null ? result : unreadable(urls.get(i)));
        }
        return results;
    }

    /** 等全部執行緒結束，最多等 limit（null 表示不限時）；時間到還有沒結束的就回傳 false。 */
    private static boolean joinAll(List<Thread> threads, Duration limit) throws InterruptedException {
        long deadline = limit == null ? 0 : System.nanoTime() + limit.toNanos();
        for (Thread thread : threads) {
            if (limit == null) {
                thread.join();
            } else if (!thread.join(Duration.ofNanos(Math.max(0, deadline - System.nanoTime())))) {
                return false;
            }
        }
        return true;
    }

    private CrawlResult load(String url) throws InterruptedException {
        Cached cached = cache.get(url);
        if (cached != null && nanoTime.getAsLong() - cached.fetchedAtNanos() < ttlNanos) {
            return cached.result();
        }
        if (failedRecently(url)) {
            return unreadable(url);
        }
        // 先取得該網站的名額再借 Crawler，避免拿著 Crawler 空等其他網站可以用的名額
        Semaphore slot = slotFor(url);
        slot.acquire();
        try {
            Crawler crawler = crawlers.take();
            try {
                CrawlResult result = crawler.crawl(url);
                // 被時間上限中斷不是網站的問題：結果可能不完整所以不快取，也不記成失敗
                if (!Thread.currentThread().isInterrupted()) {
                    if (result.pages().isEmpty()) {
                        failedAtNanos.put(url, nanoTime.getAsLong());
                    } else {
                        failedAtNanos.remove(url);
                        cache.put(url, new Cached(result, nanoTime.getAsLong()));
                    }
                }
                return result;
            } finally {
                crawlers.add(crawler);
            }
        } finally {
            slot.release();
        }
    }

    private boolean failedRecently(String url) {
        Long failedAt = failedAtNanos.get(url);
        return failedAt != null && nanoTime.getAsLong() - failedAt < FAILURE_MEMORY.toNanos();
    }

    private static CrawlResult unreadable(String url) {
        return new CrawlResult(url, List.of(), List.of(url));
    }

    /** 網址所屬網站的名額；網址無法解析時以整個網址當成一個網站。 */
    private Semaphore slotFor(String url) {
        String normalized = UrlNormalizer.normalize(url);
        String host = normalized == null ? null : UrlNormalizer.host(normalized);
        return hostSlots.computeIfAbsent(host == null ? String.valueOf(url) : host, h -> new Semaphore(maxPerHost));
    }
}
