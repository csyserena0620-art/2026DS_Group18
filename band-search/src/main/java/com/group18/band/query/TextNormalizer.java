package com.group18.band.query;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * 查詢與網頁正文共用的正規化規則。負責人：C
 */
public final class TextNormalizer {

    private static final Pattern WHITESPACE = Pattern.compile("\\s+", Pattern.UNICODE_CHARACTER_CLASS);
    private TextNormalizer() {
    }

    /** NFKC → 英文轉小寫(Locale.ROOT) → 連續空白壓成一個空格 → trim；null 回傳 ""。 */
    public static String normalize(String s) {
        if (s == null) {
            return "";
        }
        String folded = Normalizer.normalize(s, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
        return WHITESPACE.matcher(folded).replaceAll(" ").trim();
    }
}
