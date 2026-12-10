package com.group18.band.related;

import com.group18.band.crawler.Crawler;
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
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * 同時讀取多個外部頁面，並快取結果（超過 TTL 才重新讀取）。
 *
 * <p>Crawler 與它底下的 HTTP 連線一次只能處理一個請求，所以這裡準備一組彼此獨立的 Crawler，
 * 每個頁面借一個來用、用完歸還；同時讀取的頁面數量不會超過 Crawler 的數量。
 */
public final class ParallelPageLoader implements PageLoader {

    private record Cached(CrawlResult result, long fetchedAtNanos) {
    }

    private final BlockingQueue<Crawler> crawlers;
    private final long ttlNanos;
    private final LongSupplier nanoTime;
    private final Map<String, Cached> cache = new ConcurrentHashMap<>();

    /**
     * @param crawlerFactory 建立一個只讀單一頁的 Crawler
     * @param parallelism    同時讀取的頁面數量（也是 Crawler 的數量）
     */
    public ParallelPageLoader(Supplier<Crawler> crawlerFactory, int parallelism, Duration cacheTtl) {
        this(crawlerFactory, parallelism, cacheTtl, System::nanoTime);
    }

    ParallelPageLoader(Supplier<Crawler> crawlerFactory, int parallelism, Duration cacheTtl, LongSupplier nanoTime) {
        int size = Math.max(1, parallelism);
        crawlers = new ArrayBlockingQueue<>(size);
        for (int i = 0; i < size; i++) {
            crawlers.add(crawlerFactory.get());
        }
        ttlNanos = cacheTtl.toNanos();
        this.nanoTime = nanoTime;
    }

    @Override
    public List<CrawlResult> loadAll(List<String> urls) {
        List<CrawlResult> results = new ArrayList<>(urls.size());
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<CrawlResult>> futures = new ArrayList<>(urls.size());
            for (String url : urls) {
                futures.add(executor.submit(() -> load(url)));
            }
            for (int i = 0; i < urls.size(); i++) {
                results.add(resultOf(futures.get(i), urls.get(i)));
            }
        }
        return results;
    }

    private CrawlResult load(String url) throws InterruptedException {
        Cached cached = cache.get(url);
        if (cached != null && nanoTime.getAsLong() - cached.fetchedAtNanos() < ttlNanos) {
            return cached.result();
        }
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
    }

    private static CrawlResult resultOf(Future<CrawlResult> future, String url) {
        try {
            return future.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException e) {
            // 單一頁面失敗：當成讀不到
        }
        return new CrawlResult(url, List.of(), List.of(url));
    }
}
