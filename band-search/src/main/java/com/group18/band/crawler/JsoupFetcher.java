package com.group18.band.crawler;

import org.jsoup.Connection;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;

/**
 * 以 jsoup 連線真實網站。負責人：B
 */
public final class JsoupFetcher implements HtmlFetcher {

    private final CrawlHttp http;

    public JsoupFetcher(int timeoutMs, String userAgent) {
        http = new CrawlHttp(timeoutMs, userAgent, 0);
    }

    @Override
    public String fetch(String url) throws FetchException {
        URI uri = UrlNormalizer.httpUri(url);
        if (uri == null) {
            throw new FetchException("網址必須是絕對 HTTP(S) 網址：" + url);
        }
        try {
            return htmlBody(http.get(uri));
        } catch (IOException | IllegalArgumentException | UncheckedIOException exception) {
            throw new FetchException("無法讀取 HTML：" + url, exception);
        }
    }

    static String htmlBody(Connection.Response response) throws IOException, FetchException {
        if (!CrawlHttp.isSuccess(response.statusCode())) {
            response.bodyStream().close();
            throw new FetchException("HTTP " + response.statusCode() + "：" + response.url());
        }
        if (!CrawlHttp.isHtml(response.contentType())) {
            response.bodyStream().close();
            throw new FetchException("回應內容並非 HTML：" + response.url());
        }
        return response.readBody();
    }
}
