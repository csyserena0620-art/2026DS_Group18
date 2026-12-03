package com.group18.band.model;

import java.util.List;

/**
 * HTMLHandler 解析單一網頁的結果。負責人：A（合約，凍結）
 *
 * @param url      已正規化的網址
 * @param title    網頁標題
 * @param bodyText 正文；不含 script/style/noscript，連續空白已壓成單一空格
 * @param links    已正規化、去重的絕對網址
 */
public record PageContent(String url, String title, String bodyText, List<String> links) {
}
