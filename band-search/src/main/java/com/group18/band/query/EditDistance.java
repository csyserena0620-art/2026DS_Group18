package com.group18.band.query;

/**
 * Levenshtein 編輯距離：把 a 改成 b 最少要「換一個字、刪一個字、加一個字」幾次。負責人：C
 *
 * <p>以 Unicode code point 為單位計算，不用 Java 的 char：罕用中文字與 emoji 在 Java 字串中佔兩個 char，
 * 若用 char 計算，換掉一個罕用字會被算成兩次。
 *
 * <p>動態規劃：d[i][j] = a 的前 i 個字改成 b 的前 j 個字的最少次數，
 * d[i][j] = min(d[i-1][j] + 1（刪）, d[i][j-1] + 1（加）, d[i-1][j-1] + (a[i] == b[j] ? 0 : 1)（換）)。
 * 只保留上一列，空間 O(|b|)、時間 O(|a| × |b|)。
 */
public final class EditDistance {

    private EditDistance() {
    }

    /** 完整的編輯距離；null 視為空字串。 */
    public static int distance(String a, String b) {
        return distance(a, b, Integer.MAX_VALUE - 1);
    }

    /**
     * 有上限的編輯距離：確定超過 max 時提早結束並回傳 max + 1。
     * 拼字修正只在乎「是否在門檻內」，和數百個名稱逐一比對時，大部分名稱在前幾列就能排除。
     *
     * @param max 上限，至少為 0
     * @return 編輯距離；大於 max 時一律回傳 max + 1
     */
    public static int distance(String a, String b, int max) {
        if (max < 0) {
            throw new IllegalArgumentException("max 不可小於 0：" + max);
        }
        int[] s = codePoints(a);
        int[] t = codePoints(b);
        // 長度差就是至少要加或刪的字數
        if (Math.abs(s.length - t.length) > max) {
            return max + 1;
        }
        if (s.length == 0 || t.length == 0) {
            return Math.max(s.length, t.length);
        }

        int[] previous = new int[t.length + 1];
        int[] current = new int[t.length + 1];
        for (int j = 0; j <= t.length; j++) {
            previous[j] = j;
        }
        for (int i = 1; i <= s.length; i++) {
            current[0] = i;
            int rowMin = current[0];
            for (int j = 1; j <= t.length; j++) {
                int substitute = previous[j - 1] + (s[i - 1] == t[j - 1] ? 0 : 1);
                int delete = previous[j] + 1;
                int insert = current[j - 1] + 1;
                current[j] = Math.min(substitute, Math.min(delete, insert));
                rowMin = Math.min(rowMin, current[j]);
            }
            // 之後每一列都不會比這一列的最小值更小：整列都超過 max，最後結果一定也超過
            if (rowMin > max) {
                return max + 1;
            }
            int[] swap = previous;
            previous = current;
            current = swap;
        }
        int result = previous[t.length];
        return result > max ? max + 1 : result;
    }

    private static int[] codePoints(String s) {
        return s == null ? new int[0] : s.codePoints().toArray();
    }
}
