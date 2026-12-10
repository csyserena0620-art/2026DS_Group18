package com.group18.band.related;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * 外部搜尋 API 用的最小 HTTP 介面；測試時可換成假的實作，不必連網。
 */
public interface HttpTransport {

    /** GET 並回傳回應本文；非 2xx 或連線失敗時拋出 IOException。 */
    String get(URI uri) throws IOException;

    /** 以 JSON 本文 POST，可帶 Bearer token（null 表示不帶）；非 2xx 或連線失敗時拋出 IOException。 */
    String postJson(URI uri, String json, String bearerToken) throws IOException;

    /** 以 JDK HttpClient 實作，所有請求都帶上指定的 User-Agent 與逾時。 */
    static HttpTransport jdk(int timeoutMs, String userAgent) {
        Duration timeout = Duration.ofMillis(timeoutMs);
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(timeout)
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        return new HttpTransport() {
            @Override
            public String get(URI uri) throws IOException {
                return send(HttpRequest.newBuilder(uri).GET());
            }

            @Override
            public String postJson(URI uri, String json, String bearerToken) throws IOException {
                HttpRequest.Builder request = HttpRequest.newBuilder(uri)
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8));
                if (bearerToken != null) {
                    request.header("Authorization", "Bearer " + bearerToken);
                }
                return send(request);
            }

            private String send(HttpRequest.Builder request) throws IOException {
                request.timeout(timeout).header("User-Agent", userAgent);
                try {
                    HttpResponse<String> response = client.send(request.build(),
                            HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                    if (response.statusCode() / 100 != 2) {
                        String detail = response.body() == null ? "" : response.body().strip();
                        if (detail.length() > 200) {
                            detail = detail.substring(0, 200) + "…";
                        }
                        throw new IOException("HTTP " + response.statusCode()
                                + (detail.isEmpty() ? "" : " " + detail));
                    }
                    return response.body();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IOException("請求被中斷", e);
                }
            }
        };
    }
}
