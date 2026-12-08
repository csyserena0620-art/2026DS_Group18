package com.group18.band.query;

import java.util.Map;

/**
 * 關鍵字權重表。負責人：C
 */
public final class WeightTable {

    private static final Map<String, Integer> WEIGHTS = Map.of(
            "演唱會", 3, "成名曲", 2, "曲風", 2, "樂團", 1);

    /** 演唱會 3、成名曲 2、曲風 2、樂團 1。 */
    public static WeightTable defaults() {
        return new WeightTable();
    }

    /** 不在表內的詞回傳 1。 */
    public int weightOf(String normalizedText) {
        return WEIGHTS.getOrDefault(normalizedText, 1);
    }
}
