package com.group18.band.model;

/**
 * POST /api/recommend 的請求。負責人：A（合約，凍結）
 *
 * @param goal       live｜works｜style
 * @param taiwanOnly 只在 goal=live 時需要
 * @param genre      曲風詞，可為 null
 * @param band       樂團名稱，可為 null
 */
public record RecommendRequest(String goal, Boolean taiwanOnly, String genre, String band) {
}
