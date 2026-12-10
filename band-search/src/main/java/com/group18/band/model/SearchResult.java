package com.group18.band.model;

import java.util.List;

/**
 * GET /api/search 的回應。負責人：A（合約，凍結；extraSources 為延伸模式新增的欄位）
 *
 * @param extraSources 延伸模式中，依這次查詢從外部搜尋加入的候選網址；基準模式為空清單
 */
public record SearchResult(String query, List<Keyword> keywords, List<RankedPage> results, List<String> warnings,
                           List<String> extraSources) {

    /** 基準模式：沒有額外的候選網址。 */
    public SearchResult(String query, List<Keyword> keywords, List<RankedPage> results, List<String> warnings) {
        this(query, keywords, results, warnings, List.of());
    }
}
