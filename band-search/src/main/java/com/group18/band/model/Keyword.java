package com.group18.band.model;

/**
 * 一個查詢關鍵字。負責人：A（合約，凍結）
 *
 * @param text   已正規化的文字（見 TextNormalizer）
 * @param weight 權重，至少為 1
 */
public record Keyword(String text, int weight) {
}
