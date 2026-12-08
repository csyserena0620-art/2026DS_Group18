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
import com.group18.band.rank.WebTree;
import com.group18.band.rank.WebTreeBuilder;

import java.util.ArrayList;
import java.util.List;

/**
 * 階層加權搜尋：解析查詢 → 爬取（快取）→ 建樹 → 後序計分 → RankHeap 取前 K 名。負責人：A
 *
 * <p>流程見 docs/plan/01-architecture.md §4.1。單一種子讀取失敗不會讓整個搜尋失敗，只會計入 warnings。
 */
public final class SearchBandCommand extends AbstractCommand<SearchResult> {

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

        // 5. 組成回應
        List<String> warnings = new ArrayList<>();
        if (failedPages > 0) {
            warnings.add("有 " + failedPages + " 個網頁無法讀取，結果可能不完整");
        }
        return new SearchResult(parsed.raw(), keywords, ranked, warnings);
    }
}
