package com.group18.band.model;

import java.util.List;

/**
 * GET /api/search 的回應。負責人：A（合約，凍結；extraSources、suggestedQuery 為後來新增的欄位）
 *
 * @param extraSources   延伸模式中，依這次查詢從外部搜尋加入的候選網址；基準模式為空清單
 * @param suggestedQuery 樂團名疑似拼錯時建議的查詢（例如「落日飛車 演唱會」），只提示、不影響這次的結果；
 *                       沒有建議時為 null
 */
public record SearchResult(String query, List<Keyword> keywords, List<RankedPage> results, List<String> warnings,
                           List<String> extraSources, String suggestedQuery) {

    /** 基準模式：沒有額外的候選網址，也沒有拼字建議。 */
    public SearchResult(String query, List<Keyword> keywords, List<RankedPage> results, List<String> warnings) {
        this(query, keywords, results, warnings, List.of(), null);
    }

    /** 沒有拼字建議。 */
    public SearchResult(String query, List<Keyword> keywords, List<RankedPage> results, List<String> warnings,
                        List<String> extraSources) {
        this(query, keywords, results, warnings, extraSources, null);
    }
}
