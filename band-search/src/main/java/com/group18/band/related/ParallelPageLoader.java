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
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * 同時讀取多個外部頁面，並快取結果（超過 TTL 才重新讀取）。
 *
 * <p>Crawler 與它底下的 HTTP 連線一次只能處理一個請求，所以這裡準備一組彼此獨立的 Crawler，
 * 每個頁面借一個來用、用完歸還；同時讀取的頁面數量不會超過 Crawler 的數量。
 *
 * <p>為了不對單一網站造成負擔，同一個網站（host）同時最多 maxPerHost 個頁面在讀取，其餘排隊等候。
 */
public final class ParallelPageLoader implements PageLoader {

    private record Cached(CrawlResult result, long fetchedAtNanos) {
    }

    private final BlockingQueue<Crawler> crawlers;
    private final long ttlNanos;
    private final LongSupplier nanoTime;
    private final Duration timeLimit;
    private final int maxPerHost;
    private final Map<String, Cached> cache = new ConcurrentHashMap<>();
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
        List<CrawlResult> results = new ArrayList<>(urls.size());
        long deadline = timeLimit == null ? Long.MAX_VALUE : System.nanoTime() + timeLimit.toNanos();
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<CrawlResult>> futures = new ArrayList<>(urls.size());
            for (String url : urls) {
                futures.add(executor.submit(() -> load(url)));
            }
            for (int i = 0; i < urls.size(); i++) {
                results.add(resultOf(futures.get(i), urls.get(i), deadline));
            }
        }
        return results;
    }

    private CrawlResult load(String url) throws InterruptedException {
        Cached cached = cache.get(url);
        if (cached != null && nanoTime.getAsLong() - cached.fetchedAtNanos() < ttlNanos) {
            return cached.result();
        }
        // 先取得該網站的名額再借 Crawler，避免拿著 Crawler 空等其他網站可以用的名額
        Semaphore slot = slotFor(url);
        slot.acquire();
        try {
            Crawler crawler = crawlers.take();
            try {
                CrawlResult result = crawler.crawl(url);
                if (!result.pages().isEmpty()) {
                    // 只快取成功的結果，暫時讀不到的頁面下次再試
                    cache.put(url, new Cached(result, nanoTime.getAsLong()));
                }
                return result;
            } finally {
                crawlers.add(crawler);
            }
        } finally {
            slot.release();
        }
    }

    /** 網址所屬網站的名額；網址無法解析時以整個網址當成一個網站。 */
    private Semaphore slotFor(String url) {
        String normalized = UrlNormalizer.normalize(url);
        String host = normalized == null ? null : UrlNormalizer.host(normalized);
        return hostSlots.computeIfAbsent(host == null ? String.valueOf(url) : host, h -> new Semaphore(maxPerHost));
    }

    /** 等到 deadline（System.nanoTime）為止；逾時就中斷該頁的讀取，當成讀不到。 */
    private static CrawlResult resultOf(Future<CrawlResult> future, String url, long deadline) {
        try {
            if (deadline == Long.MAX_VALUE) {
                return future.get();
            }
            return future.get(Math.max(0, deadline - System.nanoTime()), TimeUnit.NANOSECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException e) {
            // 單一頁面失敗：當成讀不到
        } catch (TimeoutException e) {
            future.cancel(true);
        }
        return new CrawlResult(url, List.of(), List.of(url));
    }
}
