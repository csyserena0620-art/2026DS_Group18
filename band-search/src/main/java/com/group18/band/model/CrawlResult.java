package com.group18.band.model;

import java.util.List;

/**
 * 一個種子網址的爬取結果。負責人：A（合約，凍結）
 *
 * @param rootUrl    種子網址（已正規化）
 * @param pages      依 BFS 順序排列，父頁一定在子頁之前；根頁讀取失敗時為空
 * @param failedUrls 讀取失敗的網址
 */
public record CrawlResult(String rootUrl, List<CrawledPage> pages, List<String> failedUrls) {
}
