package com.group18.band.related;

import com.group18.band.model.CrawlResult;
import com.group18.band.rank.WebTree;
import com.group18.band.rank.WebTreeBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * 用中文維基百科的搜尋 API 找「關鍵字＋主題詞（音樂／演員）」的條目，再以 /zh-tw/ 網址讀取頁面（轉成繁體中文）。
 *
 * <p>不需要 API key。每次查詢只發一次搜尋請求，避免被維基百科限流；條目頁面由 PageLoader 同時讀取並快取。
 */
public final class WikipediaFinder implements RelatedPageFinder {

    static final String SEARCH_API = "https://zh.wikipedia.org/w/api.php";
    static final String PAGE_BASE = "https://zh.wikipedia.org/zh-tw/";

    private static final ObjectMapper JSON = JsonMapper.builder().build();

    private final HttpTransport http;
    private final PageLoader pageLoader;
    private final WebTreeBuilder treeBuilder;
    private final int maxPages;

    /**
     * @param pageLoader 一律連網讀取條目頁面（不受 fetch-mode 影響）
     */
    public WikipediaFinder(HttpTransport http, PageLoader pageLoader, WebTreeBuilder treeBuilder, int maxPages) {
        this.http = http;
        this.pageLoader = pageLoader;
        this.treeBuilder = treeBuilder;
        this.maxPages = maxPages;
    }

    @Override
    public List<WebTree> find(List<String> terms, Topic topic) {
        List<String> titles;
        try {
            titles = searchTitles(String.join(" ", terms) + " " + topic.wikipediaSuffix());
        } catch (IOException | RuntimeException e) {
            return List.of();
        }

        if (titles.isEmpty()) {
            return List.of();
        }
        List<CrawlResult> pages;
        try {
            pages = pageLoader.loadAll(titles.stream().map(WikipediaFinder::pageUrl).toList());
        } catch (RuntimeException e) {
            return List.of();
        }
        List<WebTree> trees = new ArrayList<>();
        for (CrawlResult page : pages) {
            WebTree tree = treeBuilder.build(page);
            if (tree != null) {
                trees.add(tree);
            }
        }
        return trees;
    }

    private List<String> searchTitles(String query) throws IOException {
        String url = SEARCH_API + "?action=query&list=search&format=json&srprop=&srlimit=" + maxPages
                + "&srsearch=" + URLEncoder.encode(query, StandardCharsets.UTF_8);
        return parseTitles(http.get(URI.create(url)));
    }

    /** 從搜尋 API 的 JSON 取出條目標題；格式不符時回傳空清單。 */
    static List<String> parseTitles(String json) {
        List<String> titles = new ArrayList<>();
        for (JsonNode result : JSON.readTree(json).path("query").path("search")) {
            String title = result.path("title").asString("");
            if (!title.isBlank()) {
                titles.add(title);
            }
        }
        return titles;
    }

    /** 條目標題 → 繁體中文頁面網址，例如「寶可夢 旅途」→ https://zh.wikipedia.org/zh-tw/%E5%AF%B6...%E6%97%85%E9%80%94。 */
    static String pageUrl(String title) {
        String path = URLEncoder.encode(title.replace(' ', '_'), StandardCharsets.UTF_8).replace("+", "%20");
        return PAGE_BASE + path;
    }
}
