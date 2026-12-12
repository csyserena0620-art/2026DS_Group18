package com.group18.band.related;

import com.group18.band.model.CrawlResult;
import com.group18.band.model.CrawledPage;
import com.group18.band.model.PageContent;
import com.group18.band.rank.WebNode;
import com.group18.band.rank.WebTree;
import com.group18.band.rank.WebTreeBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * 用 Tavily 搜尋 API 在整個網路上找「關鍵字＋主題詞（音樂／演藝）」的頁面。需要 API key（band.related.tavily-api-key）。
 *
 * <p>Tavily 回傳每筆結果的完整內文（raw_content；沒有時用摘要），所以大部分結果直接用這份內文，不再連線重讀。
 * 只有排名最前面的 crawlTop 筆由我們自己的爬蟲讀取並往下爬一層子頁建成 WebTree，讓子頁分數加回母頁的
 * 樹狀計分也適用於外部頁面；讀不到（動態網頁、擋爬蟲、逾時）或讀到的正文太短時，同樣改用 Tavily 的內文。
 * 回傳順序就是 Tavily 的排名順序。
 *
 * <p>同一個查詢在 cacheTtl 內不重複呼叫 Tavily（省額度，也減少對結果網站的讀取）。
 * 沒有提供 PageLoader 時完全不連線讀取，直接用 Tavily 的內文當成只有根節點的樹。
 */
public final class TavilyFinder implements RelatedPageFinder {

    static final URI SEARCH_API = URI.create("https://api.tavily.com/search");

    /** 自己爬到的正文少於這個字數時，改用 Tavily 的內文（多半是靠 JavaScript 產生內容的網頁）。 */
    static final int MIN_CRAWLED_TEXT = 200;

    private static final Logger LOG = LoggerFactory.getLogger(TavilyFinder.class);

    private static final ObjectMapper JSON = JsonMapper.builder().build();

    /** Tavily 的一筆結果；text 是完整內文，沒有時是摘要。 */
    record Hit(String url, String title, String text) {
    }

    private record CachedHits(List<Hit> hits, long fetchedAtNanos) {
    }

    private final HttpTransport http;
    private final String apiKey;
    private final int maxResults;
    private final PageLoader pageLoader;
    private final WebTreeBuilder treeBuilder;
    private final int crawlTop;
    private final long cacheTtlNanos;
    private final LongSupplier nanoTime;
    private final Map<String, CachedHits> cache = new ConcurrentHashMap<>();

    /** 不連線讀取結果網頁，只用 Tavily 回傳的內文；不快取。 */
    public TavilyFinder(HttpTransport http, String apiKey, int maxResults) {
        this(http, apiKey, maxResults, null, null, 0, Duration.ZERO);
    }

    /**
     * @param pageLoader 讀取結果網頁（含一層子頁）；null 表示不連線讀取
     * @param crawlTop   排名前幾筆要自己讀取並往下爬子頁；其餘直接用 Tavily 的內文
     * @param cacheTtl   同一個查詢多久內不重複呼叫 Tavily；Duration.ZERO 表示不快取
     */
    public TavilyFinder(HttpTransport http, String apiKey, int maxResults, PageLoader pageLoader,
                        WebTreeBuilder treeBuilder, int crawlTop, Duration cacheTtl) {
        this(http, apiKey, maxResults, pageLoader, treeBuilder, crawlTop, cacheTtl, System::nanoTime);
    }

    TavilyFinder(HttpTransport http, String apiKey, int maxResults, PageLoader pageLoader,
                 WebTreeBuilder treeBuilder, int crawlTop, Duration cacheTtl, LongSupplier nanoTime) {
        this.http = http;
        this.apiKey = apiKey;
        this.maxResults = maxResults;
        this.pageLoader = pageLoader;
        this.treeBuilder = treeBuilder;
        this.crawlTop = Math.max(0, crawlTop);
        this.cacheTtlNanos = cacheTtl.toNanos();
        this.nanoTime = nanoTime;
    }

    @Override
    public List<WebTree> find(List<String> terms, Topic topic) {
        String body = JSON.writeValueAsString(Map.of(
                "query", query(terms, topic),
                "max_results", maxResults,
                "search_depth", "basic",
                "include_raw_content", true));
        List<Hit> hits = cachedHits(body);
        if (hits == null) {
            try {
                hits = parseHits(http.postJson(SEARCH_API, body, apiKey));
            } catch (IOException | RuntimeException e) {
                LOG.warn("Tavily 搜尋失敗，改用下一個來源（401 代表 key 錯誤，429／432 代表額度用完）：{}", e.getMessage());
                return List.of();
            }
            if (!hits.isEmpty() && cacheTtlNanos > 0) {
                cache.put(body, new CachedHits(hits, nanoTime.getAsLong()));
            }
        }
        if (hits.isEmpty()) {
            LOG.info("Tavily 沒有找到結果，改用下一個來源：{}", terms);
            return List.of();
        }

        // 每次查詢都建新的樹（計分會改動樹的狀態），快取的只有不可變的 Hit 與 CrawlResult
        int crawlCount = pageLoader == null ? 0 : Math.min(crawlTop, hits.size());
        List<CrawlResult> crawled = List.of();
        if (crawlCount > 0) {
            try {
                crawled = pageLoader.loadAll(hits.subList(0, crawlCount).stream().map(Hit::url).toList());
            } catch (RuntimeException e) {
                crawled = List.of();
            }
        }
        List<WebTree> trees = new ArrayList<>(hits.size());
        for (int i = 0; i < hits.size(); i++) {
            trees.add(toTree(hits.get(i), i < crawled.size() ? crawled.get(i) : null));
        }
        return trees;
    }

    /** 快取中還沒過期的結果；沒有時回傳 null。 */
    private List<Hit> cachedHits(String requestBody) {
        CachedHits cached = cache.get(requestBody);
        if (cached != null && nanoTime.getAsLong() - cached.fetchedAtNanos() < cacheTtlNanos) {
            return cached.hits();
        }
        return null;
    }

    /** 爬到了就用爬到的樹（正文太短時根頁改用 Tavily 內文）；沒爬到就只有根節點。 */
    WebTree toTree(Hit hit, CrawlResult crawl) {
        if (crawl == null || crawl.pages().isEmpty()) {
            return singleNode(hit);
        }
        List<CrawledPage> pages = new ArrayList<>(crawl.pages());
        CrawledPage root = pages.get(0);
        PageContent content = root.content();
        String title = content.title() == null || content.title().isBlank() ? hit.title() : content.title();
        String text = content.bodyText() == null ? "" : content.bodyText();
        if (text.length() < MIN_CRAWLED_TEXT && hit.text().length() > text.length()) {
            text = hit.text();
        }
        pages.set(0, new CrawledPage(root.url(), root.parentUrl(), root.depth(),
                new PageContent(content.url(), title, text, content.links())));
        WebTree tree = treeBuilder.build(new CrawlResult(crawl.rootUrl(), pages, crawl.failedUrls()));
        return tree == null ? singleNode(hit) : tree;
    }

    private static WebTree singleNode(Hit hit) {
        return new WebTree(new WebNode(hit.url(), hit.title(), hit.title() + "\n" + hit.text()));
    }

    /** 關鍵字＋主題詞，已經在關鍵字裡的主題詞不再重複，例如「茄子蛋 演唱會」＋ LIVE →「茄子蛋 演唱會 售票 演出」。 */
    static String query(List<String> terms, Topic topic) {
        List<String> words = new ArrayList<>(terms);
        for (String extra : topic.tavilySuffix().split(" ")) {
            if (!words.contains(extra)) {
                words.add(extra);
            }
        }
        return String.join(" ", words);
    }

    /** 從 Tavily 回應取出每筆結果（依排名順序），每筆做成一棵只有根節點的 WebTree。 */
    static List<WebTree> parseResults(String json) {
        return parseHits(json).stream().map(TavilyFinder::singleNode).toList();
    }

    /** 從 Tavily 回應取出 url、title 與內文（raw_content 優先，沒有時用 content 摘要）；沒有網址的略過。 */
    static List<Hit> parseHits(String json) {
        List<Hit> hits = new ArrayList<>();
        for (JsonNode result : JSON.readTree(json).path("results")) {
            String url = result.path("url").asString("");
            if (url.isBlank()) {
                continue;
            }
            String title = result.path("title").asString(url);
            String raw = result.path("raw_content").isString() ? result.path("raw_content").asString("") : "";
            String text = raw.isBlank() ? result.path("content").asString("") : raw;
            hits.add(new Hit(url, title, text));
        }
        return hits;
    }
}
