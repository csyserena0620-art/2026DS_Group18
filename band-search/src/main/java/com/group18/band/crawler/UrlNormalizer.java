package com.group18.band.crawler;

import java.net.URI;
import java.net.URISyntaxException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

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

    /**
     * 判斷「是不是同一頁」用的鍵，只用來比對、不能拿來連線：解開百分比編碼、去掉 #片段、結尾斜線與行銷追蹤參數
     * （utm_、fbclid、gclid），http 視同 https；維基百科的各種語言變體網址
     * （/wiki/、/zh-tw/、/zh-hant/、手機版 zh.m.wikipedia.org…）都視為同一頁。
     */
    public static String samePageKey(String url) {
        if (url == null) {
            return "";
        }
        String kept = withoutTrackingParams(url);
        String key;
        try {
            key = URLDecoder.decode(kept.replace("+", "%2B"), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            key = kept;
        }
        key = WIKIPEDIA_VARIANT.matcher(key).replaceFirst("https://$1.wikipedia.org/wiki/");
        if (key.startsWith("http://")) {
            key = "https://" + key.substring("http://".length());
        }
        return key.endsWith("/") ? key.substring(0, key.length() - 1) : key;
    }

    private static final Pattern TRACKING_PARAM = Pattern.compile("(?i)(?:utm_\\w+|fbclid|gclid)(?:=.*)?");

    /** 去掉 #片段與追蹤參數，其餘參數（例如 ?id=123）保留；在解開編碼前處理，參數值裡的 %26 才不會被當成分隔。 */
    private static String withoutTrackingParams(String url) {
        int hash = url.indexOf('#');
        String base = hash < 0 ? url : url.substring(0, hash);
        int question = base.indexOf('?');
        if (question < 0) {
            return base;
        }
        List<String> kept = new ArrayList<>();
        for (String param : base.substring(question + 1).split("&")) {
            if (!param.isEmpty() && !TRACKING_PARAM.matcher(param).matches()) {
                kept.add(param);
            }
        }
        String path = base.substring(0, question);
        return kept.isEmpty() ? path : path + "?" + String.join("&", kept);
    }

    /** 例如 https://zh.m.wikipedia.org/zh-hant/ 或 http://zh.wikipedia.org/zh-tw/，第 1 組是語言代碼。 */
    private static final Pattern WIKIPEDIA_VARIANT =
            Pattern.compile("^https?://([a-z-]+)\\.(?:m\\.)?wikipedia\\.org/(?:wiki|zh(?:-[a-z]+)?)/");

    private static final Set<String> SECOND_LEVEL = Set.of("com", "co", "org", "net", "edu", "gov", "idv", "or", "ne");

    /**
     * 同一個網站的代稱，用來控制抓取間隔：子網域通常是同一組伺服器，所以 a.kktix.cc 和 b.kktix.cc 都是 kktix.cc；
     * www.legacy.com.tw 是 legacy.com.tw。
     */
    static String site(String url) {
        String host = host(url);
        if (host == null) {
            return "";
        }
        String[] labels = host.split("\\.");
        int keep = labels.length > 2 && SECOND_LEVEL.contains(labels[labels.length - 2]) ? 3 : 2;
        return labels.length <= keep ? host
                : String.join(".", List.of(labels).subList(labels.length - keep, labels.length));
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
