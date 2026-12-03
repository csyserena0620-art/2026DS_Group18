package com.group18.band.crawler;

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
        throw new UnsupportedOperationException("TODO(B)");
    }

    public static String host(String normalizedUrl) {
        throw new UnsupportedOperationException("TODO(B)");
    }
}
