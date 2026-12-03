package com.group18.band.model;

import java.util.List;
import java.util.Map;

/**
 * 一筆排名結果（只有根頁會出現在排名中）。負責人：A（合約，凍結）
 *
 * @param rank        名次，從 1 開始
 * @param url         根頁網址
 * @param title       根頁標題
 * @param totalScore  T(p) = B(p) + Σ T(c)
 * @param ownScore    B(p)
 * @param hits        整棵子樹的命中次數加總
 * @param topChildren 最多 3 筆、總分大於 0、依總分遞減
 */
public record RankedPage(int rank, String url, String title, double totalScore, double ownScore,
                         Map<String, Integer> hits, List<ChildLink> topChildren) {
}
