package com.group18.band.crawler;

/**
 * 取得網址的 HTML 原始內容。負責人：B
 */
public interface HtmlFetcher {

    String fetch(String url) throws FetchException;
}
