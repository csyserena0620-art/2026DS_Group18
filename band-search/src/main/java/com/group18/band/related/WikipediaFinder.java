package com.group18.band.related;

import com.group18.band.model.CrawlResult;
import com.group18.band.rank.WebTree;
import com.group18.band.rank.WebTreeBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 用中文維基百科的搜尋 API 找「關鍵字＋主題詞（音樂／演員）」的條目，再以 /zh-tw/ 網址讀取頁面（轉成繁體中文）。
 *
 * <p>不需要 API key。每次查詢只發一次搜尋請求，避免被維基百科限流；條目頁面由 PageLoader 同時讀取並快取。
 *
 * <p>也提供拼字建議（{@link SpellingSuggester}）：搜尋 API 的 searchinfo.suggestion 欄位。
 */
public final class WikipediaFinder implements RelatedPageFinder, SpellingSuggester {

    static final String SEARCH_API = "https://zh.wikipedia.org/w/api.php";
    static final String PAGE_BASE = "https://zh.wikipedia.org/zh-tw/";

    private static final ObjectMapper JSON = JsonMapper.builder().build();

    private static final Logger LOG = LoggerFactory.getLogger(WikipediaFinder.class);

    /** 只用來取得拼字建議（不讀取條目頁面）。 */
    public static SpellingSuggester suggester(HttpTransport http) {
        return new WikipediaFinder(http, null, null, 1);
    }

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

    /**
     * 維基百科搜尋的拼字建議（回應中的 query.searchinfo.suggestion），例如「茄子旦」可能建議「茄子蛋」。
     * 只取 1 筆搜尋結果，請求很小；沒有建議或連線失敗時回傳空值。
     */
    @Override
    public Optional<String> suggest(String query) {
        if (query == null || query.isBlank()) {
            return Optional.empty();
        }
        try {
            return parseSuggestion(http.get(searchUri(query, 1)));
        } catch (IOException | RuntimeException e) {
            LOG.debug("維基百科拼字建議失敗，略過：{}", e.getMessage());
            return Optional.empty();
        }
    }

    private List<String> searchTitles(String query) throws IOException {
        return parseTitles(http.get(searchUri(query, maxPages)));
    }

    /** 搜尋 API 的網址；srinfo=suggestion 讓回應附上拼字建議（搜尋條目時也順便取得，不另外收費或限流）。 */
    static URI searchUri(String query, int limit) {
        return URI.create(SEARCH_API + "?action=query&list=search&format=json&srprop=&srinfo=suggestion&srlimit="
                + limit + "&srsearch=" + URLEncoder.encode(query, StandardCharsets.UTF_8));
    }

    /** 從搜尋 API 的 JSON 取出拼字建議；沒有這個欄位或格式不符時回傳空值。 */
    static Optional<String> parseSuggestion(String json) {
        String suggestion = JSON.readTree(json).path("query").path("searchinfo").path("suggestion").asString("");
        return suggestion.isBlank() ? Optional.empty() : Optional.of(suggestion.strip());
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
