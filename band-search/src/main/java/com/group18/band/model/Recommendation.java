package com.group18.band.model;

import java.util.List;

/**
 * DecisionTree 的評估結果。負責人：A（合約，凍結）
 *
 * @param complete          答案是否足夠產生建議
 * @param missing           complete=false 時缺少的欄位名稱（goal、taiwanOnly）
 * @param suggestedKeywords 建議關鍵字
 * @param suggestedQuery    可直接送去搜尋的查詢字串
 * @param explanation       給使用者看的說明
 */
public record Recommendation(boolean complete, List<String> missing, List<String> suggestedKeywords,
                             String suggestedQuery, String explanation) {
}
