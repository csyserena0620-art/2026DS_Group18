package com.group18.band.query;

import java.util.Locale;

/**
 * 計分規則的組合，用來比較「計畫書基準」和各項優化。負責人：C
 *
 * @param defaultWeight     不在權重表的詞（樂團名等）的權重；計畫書為 1
 * @param maxCountedHits    每頁每個關鍵字最多算幾次；計畫書不設上限
 * @param titleBonusTimes   不在權重表的詞出現在標題時，一次性加「倍數 × 權重」；0 表示不加
 * @param wholeEnglishWords 英文與數字只算完整單字（band 不算 husband）
 * @param useSynonyms       是否把同義詞（例如「音樂類型」）算成標準詞（「曲風」）
 * @param childWeight       子頁總分加回母頁時乘上的比例；計畫書為 1
 * @param skipSeedChildren  本身也是種子的子頁不加回母頁
 * @param capChildren       子頁合計最多只算到和母頁自身一樣多（至少算最高分的一個子頁）；計畫書不設上限
 */
public record ScoringRules(String name, int defaultWeight, int maxCountedHits, int titleBonusTimes,
                           boolean wholeEnglishWords, boolean useSynonyms, double childWeight,
                           boolean skipSeedChildren, boolean capChildren) {

    /** 計畫書第 11–12 頁的規則：其餘詞權重 1、字面比對、不設上限、子頁分數全數加回。 */
    public static final ScoringRules PROPOSAL =
            new ScoringRules("計畫書基準", 1, Integer.MAX_VALUE, 0, false, false, 1.0, false, false);

    /** 依計畫書第 17–18 頁的改善方向調整後的版本（目前預設）。 */
    public static final ScoringRules OPTIMIZED =
            new ScoringRules("優化版", 3, 5, 2, true, true, 0.5, true, true);

    /** 依名稱取得：proposal 或 optimized（不分大小寫）。 */
    public static ScoringRules named(String name) {
        String key = name == null ? "" : name.trim().toLowerCase(Locale.ROOT);
        return switch (key) {
            case "proposal" -> PROPOSAL;
            case "optimized", "" -> OPTIMIZED;
            default -> throw new IllegalArgumentException(
                    "band.scoring-rules 必須是 proposal 或 optimized，目前為：" + name);
        };
    }

    public ScoringRules withName(String newName) {
        return new ScoringRules(newName, defaultWeight, maxCountedHits, titleBonusTimes, wholeEnglishWords,
                useSynonyms, childWeight, skipSeedChildren, capChildren);
    }

    public ScoringRules withDefaultWeight(int weight) {
        return new ScoringRules(name, weight, maxCountedHits, titleBonusTimes, wholeEnglishWords, useSynonyms,
                childWeight, skipSeedChildren, capChildren);
    }

    public ScoringRules withMaxCountedHits(int max) {
        return new ScoringRules(name, defaultWeight, max, titleBonusTimes, wholeEnglishWords, useSynonyms,
                childWeight, skipSeedChildren, capChildren);
    }

    public ScoringRules withTitleBonusTimes(int times) {
        return new ScoringRules(name, defaultWeight, maxCountedHits, times, wholeEnglishWords, useSynonyms,
                childWeight, skipSeedChildren, capChildren);
    }

    public ScoringRules withWholeEnglishWords(boolean whole) {
        return new ScoringRules(name, defaultWeight, maxCountedHits, titleBonusTimes, whole, useSynonyms,
                childWeight, skipSeedChildren, capChildren);
    }

    public ScoringRules withSynonyms(boolean synonyms) {
        return new ScoringRules(name, defaultWeight, maxCountedHits, titleBonusTimes, wholeEnglishWords, synonyms,
                childWeight, skipSeedChildren, capChildren);
    }

    public ScoringRules withChildWeight(double weight, boolean skipSeeds) {
        return new ScoringRules(name, defaultWeight, maxCountedHits, titleBonusTimes, wholeEnglishWords,
                useSynonyms, weight, skipSeeds, capChildren);
    }

    public ScoringRules withCappedChildren(boolean capped) {
        return new ScoringRules(name, defaultWeight, maxCountedHits, titleBonusTimes, wholeEnglishWords,
                useSynonyms, childWeight, skipSeedChildren, capped);
    }

    public WeightTable weightTable() {
        return WeightTable.withDefaultWeight(defaultWeight);
    }

    public SynonymTable synonymTable() {
        return useSynonyms ? SynonymTable.defaults() : SynonymTable.none();
    }

    /** 不用同義詞的規則（計畫書基準）也不合併多字團名，照使用者打的空白切詞。 */
    public QueryParser queryParser() {
        return useSynonyms ? new QueryParser(weightTable(), synonymTable())
                : new QueryParser(weightTable(), synonymTable(), name -> false);
    }

    public Scorer scorer() {
        return new Scorer(synonymTable(), weightTable(), this);
    }
}
