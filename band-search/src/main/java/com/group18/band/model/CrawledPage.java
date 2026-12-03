package com.group18.band.model;

/**
 * 爬取到的一個網頁與它在階層中的位置。負責人：A（合約，凍結）
 *
 * @param url       已正規化的網址
 * @param parentUrl 第一次發現此網頁的父頁網址；根頁為 null
 * @param depth     根頁為 0
 * @param content   解析後內容
 */
public record CrawledPage(String url, String parentUrl, int depth, PageContent content) {
}
