package com.group18.band.query;

/**
 * 字面比對計次。負責人：C
 */
public final class KeywordCounter {

    private KeywordCounter() {
    }

    /** 不重疊出現次數；keyword 為空回傳 0。 */
    public static int countNonOverlapping(String text, String keyword) {
        if (keyword.isEmpty()) {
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
}
