package com.group18.band.crawler;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

/**
 * 網址正規化，用於去重與同分排序。負責人：B
 */
public final class UrlNormalizer {

    private UrlNormalizer() {
    }

    /**
     * scheme/host 轉小寫、移除 #fragment、移除預設 port、非根路徑移除結尾 /。
     *
     * @return 正規化後的網址；非 http(s) 或格式錯誤時回傳 null
     */
    public static String normalize(String url) {
        URI uri = httpUri(url);
        if (uri == null) {
            return null;
        }

        String scheme = uri.getScheme().toLowerCase(Locale.ROOT);
        StringBuilder normalized = new StringBuilder(scheme).append("://");
        if (uri.getRawUserInfo() != null) {
            normalized.append(uri.getRawUserInfo()).append('@');
        }
        normalized.append(uri.getHost().toLowerCase(Locale.ROOT));

        int port = uri.getPort();
        int defaultPort = scheme.equals("https") ? 443 : 80;
        if (port != -1 && port != defaultPort) {
            normalized.append(':').append(port);
        }

        String path = uri.getRawPath();
        int end = path.length();
        while (end > 1 && path.charAt(end - 1) == '/') {
            end--;
        }
        // 空路徑與 / 指向同一根頁。
        normalized.append(path.isEmpty() ? "/" : path.substring(0, end));
        if (uri.getRawQuery() != null) {
            normalized.append('?').append(uri.getRawQuery());
        }
        return normalized.toString();
    }

    public static String host(String normalizedUrl) {
        URI uri = httpUri(normalizedUrl);
        return uri == null ? null : uri.getHost().toLowerCase(Locale.ROOT);
    }

    static URI httpUri(String url) {
        if (url == null) {
            return null;
        }
        try {
            URI uri = new URI(url);
            if (uri.getHost() != null && uri.getPort() <= 65_535
                    && ("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))) {
                return uri;
            }
        } catch (URISyntaxException exception) {
            return null;
        }
        return null;
    }
}
