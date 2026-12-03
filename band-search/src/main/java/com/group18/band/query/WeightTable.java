package com.group18.band.query;

/**
 * 關鍵字權重表。負責人：C
 */
public final class WeightTable {

    /** 演唱會 3、成名曲 2、曲風 2、樂團 1。 */
    public static WeightTable defaults() {
        throw new UnsupportedOperationException("TODO(C)");
    }

    /** 不在表內的詞回傳 1。 */
    public int weightOf(String normalizedText) {
        throw new UnsupportedOperationException("TODO(C)");
    }
}
