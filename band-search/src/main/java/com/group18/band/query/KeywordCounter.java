package com.group18.band.query;

import java.util.List;

/**
 * 字面比對計次。負責人：C
 */
public final class KeywordCounter {

    private KeywordCounter() {
    }

    /** 不重疊出現次數；text 為 null、keyword 為 null 或空字串時回傳 0。 */
    public static int countNonOverlapping(String text, String keyword) {
        if (text == null || keyword == null || keyword.isEmpty()) {
            return 0;
        }

        int count = 0;
        int fromIndex = 0;
        int matchIndex;
        while ((matchIndex = text.indexOf(keyword, fromIndex)) >= 0) {
            count++;
            fromIndex = matchIndex + keyword.length();
        }
        return count;
    }

    /**
     * 多種寫法合計的不重疊出現次數：依清單順序比對（呼叫端應把長的詞放前面），
     * 已被前面寫法占用的字不會再被計算，所以「代表作品」不會同時算成「代表作」。
     */
    public static int countNonOverlapping(String text, List<String> variants) {
        if (text == null || variants == null || variants.isEmpty()) {
            return 0;
        }
        if (variants.size() == 1) {
            return countNonOverlapping(text, variants.get(0));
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
                if (isFree(used, matchIndex, end)) {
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

    private static boolean isFree(boolean[] used, int start, int end) {
        for (int i = start; i < end; i++) {
            if (used[i]) {
                return false;
            }
        }
        return true;
    }
}
