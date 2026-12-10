package com.group18.band.related;

import com.group18.band.rank.WebNode;
import com.group18.band.rank.WebTree;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 用 Tavily 搜尋 API 在整個網路上找「關鍵字＋主題詞（音樂／演藝）」的頁面。需要 API key（band.related.tavily-api-key）。
 *
 * <p>直接使用 Tavily 回傳的標題與內文摘要當成頁面內容，不再逐頁連線讀取。
 */
public final class TavilyFinder implements RelatedPageFinder {

    static final URI SEARCH_API = URI.create("https://api.tavily.com/search");

    private static final Logger LOG = LoggerFactory.getLogger(TavilyFinder.class);

    private static final ObjectMapper JSON = JsonMapper.builder().build();

    private final HttpTransport http;
    private final String apiKey;
    private final int maxResults;

    public TavilyFinder(HttpTransport http, String apiKey, int maxResults) {
        this.http = http;
        this.apiKey = apiKey;
        this.maxResults = maxResults;
    }

    @Override
    public List<WebTree> find(List<String> terms, Topic topic) {
        String body = JSON.writeValueAsString(Map.of(
                "query", String.join(" ", terms) + " " + topic.tavilySuffix(),
                "max_results", maxResults,
                "search_depth", "basic"));
        try {
            List<WebTree> trees = parseResults(http.postJson(SEARCH_API, body, apiKey));
            if (trees.isEmpty()) {
                LOG.info("Tavily 沒有找到結果，改用下一個來源：{}", terms);
            }
            return trees;
        } catch (IOException | RuntimeException e) {
            LOG.warn("Tavily 搜尋失敗，改用下一個來源（401 代表 key 錯誤，429／432 代表額度用完）：{}", e.getMessage());
            return List.of();
        }
    }

    /** 從 Tavily 回應取出 url、title、content，每筆做成一棵只有根節點的 WebTree。 */
    static List<WebTree> parseResults(String json) {
        List<WebTree> trees = new ArrayList<>();
        for (JsonNode result : JSON.readTree(json).path("results")) {
            String url = result.path("url").asString("");
            if (url.isBlank()) {
                continue;
            }
            String title = result.path("title").asString(url);
            String content = result.path("content").asString("");
            trees.add(new WebTree(new WebNode(url, title, title + "\n" + content)));
        }
        return trees;
    }
}
