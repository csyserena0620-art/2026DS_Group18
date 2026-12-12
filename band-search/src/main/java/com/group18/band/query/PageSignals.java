package com.group18.band.query;

/**
 * 關鍵字計分以外、排名時參考的頁面訊號。負責人：C
 *
 * @param engineRank 這頁在外部搜尋引擎（Tavily 或維基百科搜尋）結果中的名次，從 1 開始；不是外部搜尋來的頁面為 null
 * @param freshness  頁面上活動日期的狀態（只有找演唱會時才會判斷，其他情況為 NONE）
 */
public record PageSignals(Integer engineRank, EventDates.Freshness freshness) {

    /** 沒有任何額外訊號。 */
    public static final PageSignals NONE = new PageSignals(null, EventDates.Freshness.NONE);

    public PageSignals {
        if (freshness == null) {
            freshness = EventDates.Freshness.NONE;
        }
    }
}
