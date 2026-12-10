package com.group18.band.logic;

import com.group18.band.crawler.CrawlService;
import com.group18.band.model.CrawlResult;
import com.group18.band.model.Keyword;
import com.group18.band.model.ParsedQuery;
import com.group18.band.model.RankedPage;
import com.group18.band.model.SearchResult;
import com.group18.band.query.QueryParser;
import com.group18.band.query.Scorer;
import com.group18.band.rank.RankingService;
import com.group18.band.rank.WebNode;
import com.group18.band.rank.WebTree;
import com.group18.band.rank.WebTreeBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 階層加權搜尋：解析查詢 → 爬取（快取）→ 建樹 → 後序計分 → RankHeap 取前 K 名。負責人：A
 *
 * <p>流程見 docs/plan/01-architecture.md §4.1。單一種子讀取失敗不會讓整個搜尋失敗，只會計入 warnings。
 *
 * <p>搜尋一定要有東西可看：使用者的關鍵字完全沒命中時（例如其他語言或不相關的詞），
 * 改用 {@link #FALLBACK_KEYWORDS} 重新排名；若仍沒有命中，就直接列出已爬到的來源首頁。
 * 兩種情況都會在 warnings 說明這是推薦內容。
 */
public final class SearchBandCommand extends AbstractCommand<SearchResult> {

    /** 查無命中時改用的通用關鍵字（權重與 WeightTable 一致）。 */
    static final List<Keyword> FALLBACK_KEYWORDS = List.of(
            new Keyword("演唱會", 3), new Keyword("曲風", 2), new Keyword("成名曲", 2),
            new Keyword("樂團", 1), new Keyword("音樂祭", 1), new Keyword("售票", 1));

    private final String query;
    private final int k;
    private final QueryParser parser;
    private final CrawlService crawlService;
    private final WebTreeBuilder treeBuilder;
    private final RankingService rankingService;
    private final Scorer scorer;
    private final List<String> seeds;

    public SearchBandCommand(String query, int k, QueryParser parser, CrawlService crawlService,
                             WebTreeBuilder treeBuilder, RankingService rankingService, Scorer scorer,
                             List<String> seeds) {
        this.query = query;
        this.k = k;
        this.parser = parser;
        this.crawlService = crawlService;
        this.treeBuilder = treeBuilder;
        this.rankingService = rankingService;
        this.scorer = scorer;
        this.seeds = List.copyOf(seeds);
    }

    /** @throws com.group18.band.query.InvalidQueryException 查詢格式錯誤（由 QueryParser 拋出） */
    @Override
    public SearchResult execute() {
        // 1. 解析查詢；格式錯誤直接往外拋，由 ApiExceptionHandler 轉成 400
        ParsedQuery parsed = parser.parse(query);
        List<Keyword> keywords = parsed.keywords();

        // 2–3. 逐一取得種子的爬取結果（已快取），每次查詢都新建 WebTree，不共用可變狀態
        List<WebTree> trees = new ArrayList<>();
        int failedPages = 0;
        for (String seed : seeds) {
            try {
                CrawlResult crawled = crawlService.getOrCrawl(seed);
                failedPages += crawled.failedUrls().size();
                WebTree tree = treeBuilder.build(crawled);
                if (tree != null) {
                    trees.add(tree);
                }
            } catch (UnsupportedOperationException e) {
                // 模組尚未實作不是「網頁讀不到」，往外拋讓 API 回 501，避免被當成警告吞掉
                throw e;
            } catch (RuntimeException e) {
                // 單一種子發生非預期錯誤：跳過它，繼續處理其他種子
                failedPages++;
            }
        }

        // 4. 後序計分、子頁分數加總回母頁，再用 RankHeap 取前 K 名
        List<RankedPage> ranked = rankingService.rank(trees, text -> scorer.score(text, keywords), k);

        // 5. 查無命中時的備援：先用通用關鍵字重新排名，仍為空就直接列出來源首頁
        List<String> warnings = new ArrayList<>();
        if (ranked.isEmpty() && !trees.isEmpty()) {
            ranked = rankingService.rank(trees, text -> scorer.score(text, FALLBACK_KEYWORDS), k);
            if (ranked.isEmpty()) {
                ranked = listRoots(trees, k);
            }
            if (!ranked.isEmpty()) {
                warnings.add("找不到與「" + shorten(parsed.raw().strip()) + "」直接相關的結果，以下為推薦的樂團演出資訊");
            }
        }

        // 6. 組成回應
        if (failedPages > 0) {
            warnings.add("有 " + failedPages + " 個網頁無法讀取，結果可能不完整");
        }
        return new SearchResult(parsed.raw(), keywords, ranked, warnings);
    }

    /** 提示訊息中顯示的查詢最多幾個字，避免超長輸入撐破畫面。 */
    static final int WARNING_QUERY_MAX_LENGTH = 30;

    /** 超過 {@link #WARNING_QUERY_MAX_LENGTH} 個 Unicode 字元就截斷並加上「…」。 */
    static String shorten(String text) {
        if (text.codePointCount(0, text.length()) <= WARNING_QUERY_MAX_LENGTH) {
            return text;
        }
        return text.substring(0, text.offsetByCodePoints(0, WARNING_QUERY_MAX_LENGTH)) + "…";
    }

    /** 不計分，直接依種子順序列出各來源的首頁（最多 k 筆）。 */
    private static List<RankedPage> listRoots(List<WebTree> trees, int k) {
        List<RankedPage> pages = new ArrayList<>();
        for (WebTree tree : trees) {
            if (pages.size() >= k) {
                break;
            }
            WebNode root = tree.root();
            if (root != null) {
                pages.add(new RankedPage(pages.size() + 1, root.getUrl(), root.getTitle(), 0, 0, Map.of(), List.of()));
            }
        }
        return List.copyOf(pages);
    }
}
