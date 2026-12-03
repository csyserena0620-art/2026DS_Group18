package com.group18.band.model;

import java.util.Map;

/**
 * 單一網頁的計分結果。負責人：A（合約，凍結）
 *
 * @param score B(p) = Σ Count(p, qᵢ) × wᵢ
 * @param hits  關鍵字 text → 出現次數，只放次數大於 0 的關鍵字
 */
public record ScoreDetail(double score, Map<String, Integer> hits) {
}
