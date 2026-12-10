package com.group18.band.query;

import java.util.Map;

/**
 * 關鍵字權重表。負責人：C
 */
public final class WeightTable {

    private static final Map<String, Integer> WEIGHTS = Map.of(
            "演唱會", 3, "成名曲", 2, "曲風", 2, "樂團", 1);

    /**
     * 不在表內的詞（多半是樂團名、歌名、人名）的預設權重。設成和最高的「演唱會」一樣，
     * 否則搜「落日飛車 演唱會」時，演唱會出現很多次的頁面會排在落日飛車的頁面前面。
     * 計畫書原本為 1，見 {@link ScoringRules#PROPOSAL}。
     */
    static final int DEFAULT_WEIGHT = 3;

    private final int defaultWeight;

    private WeightTable(int defaultWeight) {
        this.defaultWeight = defaultWeight;
    }

    /** 演唱會 3、成名曲 2、曲風 2、樂團 1，其餘 {@value #DEFAULT_WEIGHT}。 */
    public static WeightTable defaults() {
        return new WeightTable(DEFAULT_WEIGHT);
    }

    /** 表內權重不變，只改不在表內的詞的權重。 */
    public static WeightTable withDefaultWeight(int defaultWeight) {
        return new WeightTable(defaultWeight);
    }

    /** 是否為表內的通用詞（演唱會、成名曲、曲風、樂團）；不在表內的多半是樂團名、歌名。 */
    public boolean contains(String normalizedText) {
        return WEIGHTS.containsKey(normalizedText);
    }

    /** 不在表內的詞回傳預設權重。 */
    public int weightOf(String normalizedText) {
        return WEIGHTS.getOrDefault(normalizedText, defaultWeight);
    }
}
