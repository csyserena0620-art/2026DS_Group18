package com.group18.band.model;

import java.util.List;

/**
 * GET /api/search 的回應。負責人：A（合約，凍結）
 */
public record SearchResult(String query, List<Keyword> keywords, List<RankedPage> results, List<String> warnings) {
}
