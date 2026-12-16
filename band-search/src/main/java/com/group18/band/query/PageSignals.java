package com.group18.band.query;

import java.util.Map;

/**
 * 關鍵字計分以外、排名時參考的頁面訊號。負責人：C
 *
 * @param engineRank 這頁在外部搜尋引擎（Tavily 或維基百科搜尋）結果中的名次，從 1 開始；不是外部搜尋來的頁面為 null
 * @param freshness  頁面上活動日期的狀態（只有找演唱會時才會判斷，其他情況為 NONE）
 * @param rootHits   根頁本身（不含子頁）各關鍵字的命中次數；不知道時為 null，改看 RankedPage.hits
 * @param showbizTerms 名字附近出現幾種音樂、演藝相關的詞（見 {@link IntentRanker#termsNear}）；不需要判斷時為 null
 */
public record PageSignals(Integer engineRank, EventDates.Freshness freshness, Map<String, Integer> rootHits,
                          Integer showbizTerms) {

    /** 沒有任何額外訊號。 */
    public static final PageSignals NONE = new PageSignals(null, EventDates.Freshness.NONE);

    public PageSignals(Integer engineRank, EventDates.Freshness freshness) {
        this(engineRank, freshness, null, null);
    }

    public PageSignals(Integer engineRank, EventDates.Freshness freshness, Map<String, Integer> rootHits) {
        this(engineRank, freshness, rootHits, null);
    }

    public PageSignals {
        if (freshness == null) {
            freshness = EventDates.Freshness.NONE;
        }
    }
}
