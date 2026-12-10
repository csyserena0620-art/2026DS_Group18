package com.group18.band.logic;

import com.group18.band.crawler.CrawlService;
import com.group18.band.model.CrawlResult;
import com.group18.band.model.Keyword;
import com.group18.band.model.ParsedQuery;
import com.group18.band.model.RankedPage;
import com.group18.band.model.ScoreDetail;
import com.group18.band.model.SearchResult;
import com.group18.band.query.QueryParser;
import com.group18.band.query.Scorer;
import com.group18.band.rank.RankingService;
import com.group18.band.rank.WebNode;
import com.group18.band.rank.WebTree;
import com.group18.band.rank.WebTreeBuilder;
import com.group18.band.related.RelatedPageFinder;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 階層加權搜尋：解析查詢 → 爬取（快取）→ 建樹 → 後序計分 → RankHeap 取前 K 名。負責人：A
 *
 * <p>流程見 docs/plan/01-architecture.md §4.1。單一種子讀取失敗不會讓整個搜尋失敗，只會計入 warnings。
 *
 * <p>搜尋一定要有東西可看，而且不顯示「查無結果」。使用者的關鍵字在種子網站完全沒命中時：
 * <ol>
 *   <li>用 {@link RelatedPageFinder} 到外部找「關鍵字＋音樂」的頁面（例如寶可夢 → 寶可夢動畫音樂列表），
 *       只保留同時提到使用者關鍵字與 {@link #MUSIC_KEYWORDS} 的頁面，避免出現完全不相關的結果；</li>
 *   <li>外部也找不到時，改用 {@link #FALLBACK_KEYWORDS} 在種子網站中排名，列出熱門的樂團演出資訊；</li>
 *   <li>仍沒有命中，就直接列出已爬到的來源首頁。</li>
 * </ol>
 */
public final class SearchBandCommand extends AbstractCommand<SearchResult> {

    /** 外部頁面必須至少提到其中一個，才算「與音樂相關」。 */
    static final List<Keyword> MUSIC_KEYWORDS = List.of(
            new Keyword("主題曲", 3), new Keyword("主题曲", 3), new Keyword("歌曲", 2), new Keyword("歌手", 2),
            new Keyword("配樂", 2), new Keyword("配乐", 2), new Keyword("原聲帶", 2), new Keyword("原声带", 2),
            new Keyword("音樂", 1), new Keyword("音乐", 1), new Keyword("專輯", 1), new Keyword("专辑", 1),
            new Keyword("作曲", 1), new Keyword("演唱會", 1), new Keyword("樂團", 1));

    /** 外部也找不到時，在種子網站中改用的通用關鍵字（權重與 WeightTable 一致）。 */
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
    private final RelatedPageFinder relatedFinder;

    public SearchBandCommand(String query, int k, QueryParser parser, CrawlService crawlService,
                             WebTreeBuilder treeBuilder, RankingService rankingService, Scorer scorer,
                             List<String> seeds, RelatedPageFinder relatedFinder) {
        this.query = query;
        this.k = k;
        this.parser = parser;
        this.crawlService = crawlService;
        this.treeBuilder = treeBuilder;
        this.rankingService = rankingService;
        this.scorer = scorer;
        this.seeds = List.copyOf(seeds);
        this.relatedFinder = relatedFinder;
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

        // 5. 種子網站沒命中：先到外部找與查詢相關的音樂頁面
        if (ranked.isEmpty() && !keywords.isEmpty()) {
            ranked = relatedMusicPages(keywords);
        }

        // 6. 仍沒有結果：在種子網站中列出熱門樂團演出資訊，再不行就直接列出來源首頁
        if (ranked.isEmpty() && !trees.isEmpty()) {
            ranked = rankingService.rank(trees, text -> scorer.score(text, FALLBACK_KEYWORDS), k);
            if (ranked.isEmpty()) {
                ranked = listRoots(trees, k);
            }
        }

        // 7. 組成回應
        List<String> warnings = new ArrayList<>();
        if (failedPages > 0) {
            warnings.add("有 " + failedPages + " 個網頁無法讀取，結果可能不完整");
        }
        return new SearchResult(parsed.raw(), keywords, ranked, warnings);
    }

    /**
     * 到外部找「關鍵字＋音樂」的頁面，以使用者關鍵字加上音樂關鍵字計分，
     * 只保留同時命中至少一個使用者關鍵字與一個音樂關鍵字的頁面，最多 k 筆。
     */
    private List<RankedPage> relatedMusicPages(List<Keyword> keywords) {
        List<WebTree> related;
        try {
            related = relatedFinder.find(keywords.stream().map(Keyword::text).toList());
        } catch (RuntimeException e) {
            return List.of();
        }
        if (related.isEmpty()) {
            return List.of();
        }

        Set<String> userTerms = new HashSet<>();
        for (Keyword keyword : keywords) {
            userTerms.add(keyword.text());
        }
        List<Keyword> music = new ArrayList<>();
        Set<String> musicTerms = new HashSet<>();
        for (Keyword keyword : MUSIC_KEYWORDS) {
            if (!userTerms.contains(keyword.text())) {
                music.add(keyword);
                musicTerms.add(keyword.text());
            }
        }

        List<RankedPage> scored = rankingService.rank(related, text -> relatedScore(text, keywords, music),
                related.size());
        List<RankedPage> relevant = new ArrayList<>();
        for (RankedPage page : scored) {
            if (relevant.size() >= k) {
                break;
            }
            Set<String> hit = page.hits().keySet();
            boolean mentionsQuery = hit.stream().anyMatch(userTerms::contains);
            boolean mentionsMusic = hit.stream().anyMatch(musicTerms::contains);
            if (mentionsQuery && mentionsMusic) {
                relevant.add(new RankedPage(relevant.size() + 1, page.url(), page.title(), page.totalScore(),
                        page.ownScore(), page.hits(), page.topChildren()));
            }
        }
        return List.copyOf(relevant);
    }

    /**
     * 外部頁面的分數 = min(使用者關鍵字分數, {@link #QUERY_SCORE_CAP}) + 音樂關鍵字分數。
     * 使用者關鍵字分數設上限，排序主要看音樂內容多寡；
     * 否則像「寶可夢遊戲機制」這種大量提到寶可夢、卻很少談音樂的頁面會排在「寶可夢動畫音樂列表」前面。
     */
    private ScoreDetail relatedScore(String text, List<Keyword> userKeywords, List<Keyword> musicKeywords) {
        ScoreDetail query = scorer.score(text, userKeywords);
        ScoreDetail music = scorer.score(text, musicKeywords);
        Map<String, Integer> hits = new LinkedHashMap<>(query.hits());
        hits.putAll(music.hits());
        return new ScoreDetail(Math.min(query.score(), QUERY_SCORE_CAP) + music.score(), hits);
    }

    /** 外部頁面中，使用者關鍵字最多貢獻多少分。 */
    static final double QUERY_SCORE_CAP = 10;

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
