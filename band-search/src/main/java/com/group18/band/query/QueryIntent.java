package com.group18.band.query;

import com.group18.band.model.Keyword;

import java.util.ArrayList;
import java.util.List;

/**
 * 一次查詢的意圖與「實體」（樂團名、歌名、場地名等，使用者真正要找的對象）。負責人：C
 *
 * <p>例如「落日飛車 演唱會」→ 意圖 {@link SearchIntent#LIVE}、實體「落日飛車」；
 * 「演唱會」→ 意圖 LIVE、沒有實體。權重表內的通用詞（演唱會、曲風…）與意圖詞都不算實體。
 *
 * @param intent   查詢意圖
 * @param entities 實體關鍵字，順序與查詢的關鍵字清單相同
 */
public record QueryIntent(SearchIntent intent, List<Keyword> entities) {

    public QueryIntent {
        entities = List.copyOf(entities);
    }

    /** @param keywords 已解析的關鍵字（QueryParser 的輸出） */
    public static QueryIntent analyze(List<Keyword> keywords, WeightTable weights) {
        List<Keyword> entities = new ArrayList<>();
        for (Keyword keyword : keywords) {
            if (!weights.contains(keyword.text()) && !SearchIntent.isIntentWord(keyword.text())) {
                entities.add(keyword);
            }
        }
        return new QueryIntent(SearchIntent.detect(keywords), entities);
    }

    public boolean hasEntities() {
        return !entities.isEmpty();
    }

    /** 到外部搜尋時用的詞：有實體時只用實體（意圖改由 {@link SearchIntent#searchSuffix()} 補上），否則用全部關鍵字。 */
    public List<String> searchTerms(List<Keyword> keywords) {
        List<Keyword> source = hasEntities() ? entities : keywords;
        return source.stream().map(Keyword::text).toList();
    }
}
