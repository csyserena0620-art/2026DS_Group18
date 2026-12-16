package com.group18.band.crawler;

import org.jsoup.Connection;
import org.jsoup.Jsoup;

import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** 以 jsoup 取得 HTTP 回應，並在存取每一站之前檢查該站的 robots.txt。 */
final class CrawlHttp {

    static final class RobotsException extends IOException {
        final boolean denied;

        RobotsException(boolean denied, URI url) {
            super((denied ? "robots.txt 禁止：" : "無法確認 robots.txt：") + url);
            this.denied = denied;
        }
    }

    private static final int MAX_REDIRECTS = 5;
    private static final int ROBOTS_MAX_BYTES = 512_000;
    private static final long ROBOTS_TTL_NANOS = Duration.ofHours(24).toNanos();

    private record CachedRules(RobotsRules rules, long expiresAt) {
    }

    /**
     * 所有 CrawlHttp 共用的 robots.txt 快取（鍵為「User-Agent 換行 robots.txt 網址」）。外部頁面由多個 Crawler 同時讀取，
     * 共用快取才不會讓每個 Crawler 都去同一個網站重讀一次 robots.txt。
     */
    private static final Map<String, CachedRules> ROBOTS = new ConcurrentHashMap<>();
    private final int timeoutMs;
    private final String userAgent;
    private final long delayMs;
    private long nextRequestAt = System.nanoTime();

    CrawlHttp(int timeoutMs, String userAgent, long delayMs) {
        this.timeoutMs = timeoutMs;
        this.userAgent = userAgent;
        this.delayMs = delayMs;
    }

    /** 可由多個執行緒同時呼叫；同一網站一次一個請求由 {@link Crawler} 控制。 */
    Connection.Response get(URI url) throws IOException {
        for (int redirects = 0; ; redirects++) {
            CachedRules cached = rulesAt(url);
            if (!cached.rules().allows(url)) {
                throw new RobotsException(true, url);
            }
            // 頁面逐跳檢查 robots.txt，避免自動重新導向先讀取受限制的網址。
            Connection.Response response = request(url, false, 0);
            String location = response.header("Location");
            if (location == null || !isRedirect(response.statusCode())) {
                return response;
            }
            response.bodyStream().close();
            if (redirects == MAX_REDIRECTS) {
                throw new IOException("超過重新導向上限：" + url);
            }
            url = url.resolve(location);
        }
    }

    private CachedRules rulesAt(URI url) throws IOException {
        if (url.getHost() == null || !("http".equalsIgnoreCase(url.getScheme())
                || "https".equalsIgnoreCase(url.getScheme()))) {
            throw new IOException("網址必須是絕對 HTTP(S) 網址：" + url);
        }
        URI robotsUrl = url.resolve("/robots.txt");
        String cacheKey = userAgent + "\n" + robotsUrl;
        CachedRules cached = ROBOTS.get(cacheKey);
        if (cached != null && System.nanoTime() - cached.expiresAt() < 0) {
            return cached;
        }

        Connection.Response response;
        try {
            response = request(robotsUrl, true, ROBOTS_MAX_BYTES);
        } catch (IOException exception) {
            if (Thread.currentThread().isInterrupted()) {
                throw exception;
            }
            RobotsException failure = new RobotsException(false, url);
            failure.initCause(exception);
            throw failure;
        }
        int status = response.statusCode();
        RobotsRules rules;
        if (isSuccess(status) && !isHtml(response.contentType())) {
            rules = RobotsRules.parse(response.readBody(), userAgent);
        } else {
            response.bodyStream().close();
            if (status != 404 && status != 410) {
                throw new RobotsException(false, url);
            }
            rules = RobotsRules.allowAll();
        }

        cached = new CachedRules(rules, System.nanoTime() + ROBOTS_TTL_NANOS);
        ROBOTS.put(cacheKey, cached);
        return cached;
    }

    private Connection.Response request(URI url, boolean followRedirects, int maxBytes) throws IOException {
        if (delayMs > 0) {
            try {
                Thread.sleep(Duration.ofNanos(reserveTurn()));
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new IOException("等候下一次 HTTP 請求時中斷", exception);
            }
        }
        return Jsoup.connect(url.toASCIIString()).timeout(timeoutMs).userAgent(userAgent)
                .followRedirects(followRedirects).maxBodySize(maxBytes)
                .ignoreHttpErrors(true).ignoreContentType(true).execute();
    }

    /** 排到下一個可以送出請求的時間，回傳還要等幾奈秒；請求之間至少隔 delayMs。 */
    private synchronized long reserveTurn() {
        long now = System.nanoTime();
        long wait = Math.max(0, nextRequestAt - now);
        nextRequestAt = now + wait + Duration.ofMillis(delayMs).toNanos();
        return wait;
    }

    static boolean isSuccess(int status) {
        return status >= 200 && status < 300;
    }

    static boolean isHtml(String contentType) {
        if (contentType == null) {
            return false;
        }
        String mimeType = contentType.split(";", 2)[0].strip().toLowerCase(Locale.ROOT);
        return mimeType.equals("text/html") || mimeType.equals("application/xhtml+xml");
    }

    private static boolean isRedirect(int status) {
        return status == 301 || status == 302 || status == 303 || status == 307 || status == 308;
    }
}
