package com.group18.band.crawler;

/**
 * 從 classpath 讀取 HTML 快照；目錄內的 index.json 格式為 { "正規化網址": "檔名.html" }。負責人：B
 */
public final class FixtureFetcher implements HtmlFetcher {

    public FixtureFetcher(String classpathDir) {
        // TODO(B)
    }

    @Override
    public String fetch(String url) throws FetchException {
        throw new UnsupportedOperationException("TODO(B)");
    }
}
