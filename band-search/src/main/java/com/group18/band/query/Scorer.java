package com.group18.band.query;

import com.group18.band.model.Keyword;
import com.group18.band.model.ScoreDetail;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 單頁計分。負責人：C
 *
 * <p>B(p) = Σ min(Count(p, qᵢ), 上限) × wᵢ ＋ 標題加分，細節由 {@link ScoringRules} 決定：
 * <ul>
 *   <li>Count 可以把同義詞的各種寫法合計，例如關鍵字「曲風」也計入正文裡的「音樂類型」。</li>
 *   <li>每個關鍵字最多算幾次，避免長頁面（例如售票頁）只靠篇幅取勝；hits 仍記錄原始次數，介面照樣顯示。</li>
 *   <li>不在權重表的詞（多半是樂團名）出現在標題時，一次性加「倍數 × wᵢ」，每詞只加一次。</li>
 * </ul>
 * 預設使用 {@link ScoringRules#OPTIMIZED}；{@link ScoringRules#PROPOSAL} 即計畫書的 B(p) = Σ Count × w。
 */
public final class Scorer {

    /** 優化版每個關鍵字在單頁最多計入分數的次數。 */
    public static final int MAX_COUNTED_HITS = ScoringRules.OPTIMIZED.maxCountedHits();

    /** 優化版標題加分 = 這個倍數 × 關鍵字權重。 */
    public static final int TITLE_BONUS_TIMES = ScoringRules.OPTIMIZED.titleBonusTimes();

    private final SynonymTable synonyms;
    private final WeightTable weights;
    private final ScoringRules rules;

    /** 使用預設同義詞表、權重表與優化版規則。 */
    public Scorer() {
        this(SynonymTable.defaults());
    }

    public Scorer(SynonymTable synonyms) {
        this(synonyms, WeightTable.defaults(), ScoringRules.OPTIMIZED);
    }

    public Scorer(SynonymTable synonyms, WeightTable weights, ScoringRules rules) {
        this.synonyms = synonyms;
        this.weights = weights;
        this.rules = rules;
    }

    /** 只看正文，沒有標題加分。 */
    public ScoreDetail score(String bodyText, List<Keyword> keywords) {
        return score(null, bodyText, keywords);
    }

    /** 正文計分再加上標題加分；title 為 null 時不加分。 */
    public ScoreDetail score(String title, String bodyText, List<Keyword> keywords) {
        String text = TextNormalizer.normalize(bodyText);
        String normalizedTitle = title == null ? "" : TextNormalizer.normalize(title);
        boolean whole = rules.wholeEnglishWords();
        Map<String, Integer> hits = new LinkedHashMap<>();
        double score = 0;
        for (Keyword keyword : keywords) {
            List<String> variants = synonyms.variants(keyword.text());
            int count = KeywordCounter.countNonOverlapping(text, variants, whole);
            if (count > 0) {
                hits.put(keyword.text(), count);
                score += (double) Math.min(count, rules.maxCountedHits()) * keyword.weight();
            }
            if (rules.titleBonusTimes() > 0 && !weights.contains(keyword.text())
                    && KeywordCounter.countNonOverlapping(normalizedTitle, variants, whole) > 0) {
                score += (double) rules.titleBonusTimes() * keyword.weight();
            }
        }
        return new ScoreDetail(score, hits);
    }
}
