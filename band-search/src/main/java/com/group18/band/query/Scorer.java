package com.group18.band.query;

import com.group18.band.model.Keyword;
import com.group18.band.model.ScoreDetail;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 單頁計分 B(p) = Σ Count(p, qᵢ) × wᵢ。負責人：C
 *
 * <p>Count 會把同義詞的各種寫法合計，例如關鍵字「曲風」也計入正文裡的「音樂類型」。
 */
public final class Scorer {

    private final SynonymTable synonyms;

    /** 使用預設同義詞表。 */
    public Scorer() {
        this(SynonymTable.defaults());
    }

    public Scorer(SynonymTable synonyms) {
        this.synonyms = synonyms;
    }

    public ScoreDetail score(String bodyText, List<Keyword> keywords) {
        String text = TextNormalizer.normalize(bodyText);
        Map<String, Integer> hits = new LinkedHashMap<>();
        double score = 0;
        for (Keyword keyword : keywords) {
            int count = KeywordCounter.countNonOverlapping(text, synonyms.variants(keyword.text()));
            if (count > 0) {
                hits.put(keyword.text(), count);
                score += (double) count * keyword.weight();
            }
        }
        return new ScoreDetail(score, hits);
    }
}
