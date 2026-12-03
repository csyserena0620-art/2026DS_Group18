package com.group18.band.crawler;

import com.group18.band.model.CrawlResult;

import java.time.Duration;

/**
 * 爬取結果的執行緒安全記憶體快取，超過 TTL 才重新爬。負責人：B
 */
public final class CrawlService {

    public CrawlService(Crawler crawler, Duration cacheTtl) {
        // TODO(B)
    }

    public CrawlResult getOrCrawl(String rootUrl) {
        throw new UnsupportedOperationException("TODO(B)");
    }

    public void clear() {
        throw new UnsupportedOperationException("TODO(B)");
    }
}
