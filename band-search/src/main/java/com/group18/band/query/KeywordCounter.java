package com.group18.band.query;

import java.util.List;

/**
 * 字面比對計次。負責人：C
 *
 * <p>英文與數字要比對完整單字：關鍵字開頭（或結尾）是英數字時，前一個（或後一個）字元不能也是英數字，
 * 所以 band 會命中「indie band」，但不會命中 husband、bandwidth。
 * 中文維持子字串比對，「滅火器樂團」仍算命中「樂團」。
 */
public final class KeywordCounter {

    private KeywordCounter() {
    }

    /** 不重疊出現次數（英文只算完整單字）；text 為 null、keyword 為 null 或空字串時回傳 0。 */
    public static int countNonOverlapping(String text, String keyword) {
        return countNonOverlapping(text, keyword, true);
    }

    /** 同上；wholeEnglishWords 為 false 時是計畫書的純字面比對，band 也會算到 husband 裡。 */
    public static int countNonOverlapping(String text, String keyword, boolean wholeEnglishWords) {
        if (keyword == null) {
            return 0;
        }
        return countNonOverlapping(text, List.of(keyword), wholeEnglishWords);
    }

    /**
     * 多種寫法合計的不重疊出現次數：依清單順序比對（呼叫端應把長的詞放前面），
     * 已被前面寫法占用的字不會再被計算，所以「代表作品」不會同時算成「代表作」。
     */
    public static int countNonOverlapping(String text, List<String> variants) {
        return countNonOverlapping(text, variants, true);
    }

    public static int countNonOverlapping(String text, List<String> variants, boolean wholeEnglishWords) {
        if (text == null || variants == null || variants.isEmpty()) {
            return 0;
        }

        boolean[] used = new boolean[text.length()];
        int count = 0;
        for (String variant : variants) {
            if (variant == null || variant.isEmpty()) {
                continue;
            }
            int fromIndex = 0;
            int matchIndex;
            while ((matchIndex = text.indexOf(variant, fromIndex)) >= 0) {
                int end = matchIndex + variant.length();
                if (isFree(used, matchIndex, end)
                        && (!wholeEnglishWords || onWordBoundary(text, matchIndex, end))) {
                    for (int i = matchIndex; i < end; i++) {
                        used[i] = true;
                    }
                    count++;
                    fromIndex = end;
                } else {
                    fromIndex = matchIndex + 1;
                }
            }
        }
        return count;
    }

    /** text[start, end) 的頭尾若是英數字，外側相鄰字元就不能也是英數字。 */
    static boolean onWordBoundary(String text, int start, int end) {
        if (isAsciiWordChar(text.charAt(start)) && start > 0 && isAsciiWordChar(text.charAt(start - 1))) {
            return false;
        }
        return !(isAsciiWordChar(text.charAt(end - 1)) && end < text.length() && isAsciiWordChar(text.charAt(end)));
    }

    private static boolean isAsciiWordChar(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9');
    }

    private static boolean isFree(boolean[] used, int start, int end) {
        for (int i = start; i < end; i++) {
            if (used[i]) {
                return false;
            }
        }
        return true;
    }
}
