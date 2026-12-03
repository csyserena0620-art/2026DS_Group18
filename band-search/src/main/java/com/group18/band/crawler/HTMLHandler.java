package com.group18.band.crawler;

import com.group18.band.model.PageContent;

import java.util.List;

/**
 * 取得 HTML、解析標籤與正文、擷取子連結。負責人：B
 */
public final class HTMLHandler {

    public HTMLHandler(HtmlFetcher fetcher) {
        // TODO(B)
    }

    /** 委派給 fetcher 取得原始 HTML。 */
    public String getHTML(String url) throws FetchException {
        throw new UnsupportedOperationException("TODO(B)");
    }

    /** 以 jsoup 解析，再用 TagStack 迭代走訪 DOM 擷取正文、標題與連結。 */
    public PageContent parseTags(String url, String html) {
        throw new UnsupportedOperationException("TODO(B)");
    }

    /** 過濾後的子連結（排除 null、二進位檔；sameHostOnly 時只留同 host）。 */
    public List<String> getSubLinks(PageContent page, String rootHost, boolean sameHostOnly) {
        throw new UnsupportedOperationException("TODO(B)");
    }
}
