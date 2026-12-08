package com.group18.band.crawler;

import com.group18.band.model.CrawlResult;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * 爬取結果的執行緒安全記憶體快取，超過 TTL 才重新爬。負責人：B
 */
public final class CrawlService {

    private record CachedResult(CrawlResult result, long fetchedAtNanos) {
    }

    private final Crawler crawler;
    private final long ttlNanos;
    private final LongSupplier nanoTime;
    private final ConcurrentHashMap<String, CachedResult> cache = new ConcurrentHashMap<>();

    public CrawlService(Crawler crawler, Duration cacheTtl) {
        this(crawler, cacheTtl, System::nanoTime);
    }

    CrawlService(Crawler crawler, Duration cacheTtl, LongSupplier nanoTime) {
        this.crawler = crawler;
        ttlNanos = cacheTtl.toNanos();
        this.nanoTime = nanoTime;
    }

    public CrawlResult getOrCrawl(String rootUrl) {
        String root = UrlNormalizer.normalize(rootUrl);
        if (root == null) {
            return crawler.crawl(rootUrl);
        }
        return cache.compute(root, (url, cached) -> {
            if (cached != null && nanoTime.getAsLong() - cached.fetchedAtNanos() < ttlNanos) {
                return cached;
            }
            CrawlResult result = crawler.crawl(url);
            return new CachedResult(result, nanoTime.getAsLong());
        }).result();
    }

    public void clear() {
        cache.clear();
    }
}
