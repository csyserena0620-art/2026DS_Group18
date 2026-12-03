package com.group18.band.crawler;

/**
 * 爬蟲限制設定。負責人：B
 *
 * @param maxDepth        子連結展開的最大深度（根頁為 0）
 * @param maxPagesPerRoot 每個根頁最多收集幾頁（含根頁）
 * @param delayMs         每次讀取之間的等待毫秒數
 * @param sameHostOnly    是否只爬與根頁相同 host 的網址
 */
public record CrawlConfig(int maxDepth, int maxPagesPerRoot, long delayMs, boolean sameHostOnly) {
}
