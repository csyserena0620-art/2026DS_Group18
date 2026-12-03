package com.group18.band.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * application.properties 中 band.* 的設定。負責人：A
 *
 * @param fetchMode  live｜fixture｜hybrid
 * @param fixtureDir FixtureFetcher 讀取的 classpath 目錄
 * @param seeds      種子網址
 * @param crawl      爬蟲限制
 * @param search     搜尋參數
 */
@ConfigurationProperties("band")
public record BandProperties(String fetchMode, String fixtureDir, List<String> seeds, Crawl crawl, Search search) {

    public record Crawl(int maxDepth, int maxPagesPerRoot, int timeoutMs, long delayMs, boolean sameHostOnly,
                        int cacheTtlMinutes, String userAgent) {
    }

    public record Search(int defaultK, int maxK) {
    }
}
