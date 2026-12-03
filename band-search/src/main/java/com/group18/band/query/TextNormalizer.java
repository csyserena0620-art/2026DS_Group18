package com.group18.band.query;

/**
 * 查詢與網頁正文共用的正規化規則。負責人：C
 */
public final class TextNormalizer {

    private TextNormalizer() {
    }

    /** NFKC → 英文轉小寫(Locale.ROOT) → 連續空白壓成一個空格 → trim；null 回傳 ""。 */
    public static String normalize(String s) {
        throw new UnsupportedOperationException("TODO(C)");
    }
}
