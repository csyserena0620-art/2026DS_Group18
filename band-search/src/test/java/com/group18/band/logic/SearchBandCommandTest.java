package com.group18.band.logic;

import com.group18.band.crawler.CrawlService;
import com.group18.band.model.CrawlResult;
import com.group18.band.model.Keyword;
import com.group18.band.model.ParsedQuery;
import com.group18.band.model.RankedPage;
import com.group18.band.model.ScoreDetail;
import com.group18.band.model.SearchResult;
import com.group18.band.query.InvalidQueryException;
import com.group18.band.query.QueryParser;
import com.group18.band.query.Scorer;
import com.group18.band.query.SpellingCorrector;
import com.group18.band.query.WeightTable;
import com.group18.band.rank.PageScorer;
import com.group18.band.rank.RankingService;
import com.group18.band.rank.WebNode;
import com.group18.band.rank.WebTree;
import com.group18.band.rank.WebTreeBuilder;
import com.group18.band.related.RelatedPageFinder;
import com.group18.band.related.SpellingSuggester;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;


import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * SearchBandCommand 單元測試：其他模組一律用 Mockito 假造。負責人：A
 */
class SearchBandCommandTest {

    private static final String SEED_A = "https://a.test/";
    private static final String SEED_B = "https://b.test/";
    private static final List<Keyword> KEYWORDS = List.of(new Keyword("演唱會", 3), new Keyword("落日飛車", 1));

    private QueryParser parser;
    private CrawlService crawlService;
    private WebTreeBuilder treeBuilder;
    private RankingService rankingService;
    private Scorer scorer;

    @BeforeEach
    void setUp() {
        parser = mock(QueryParser.class);
        crawlService = mock(CrawlService.class);
        // 真正的 getOrCrawlAll 會同時爬；這裡逐一轉給 getOrCrawl，單一種子出錯時回傳讀不到
        when(crawlService.getOrCrawlAll(anyList())).thenAnswer(call -> {
            List<CrawlResult> results = new ArrayList<>();
            for (String seed : call.<List<String>>getArgument(0)) {
                try {
                    results.add(crawlService.getOrCrawl(seed));
                } catch (IllegalStateException e) {
                    results.add(new CrawlResult(seed, List.of(), List.of(seed)));
                }
            }
            return results;
        });
        treeBuilder = mock(WebTreeBuilder.class);
        rankingService = mock(RankingService.class);
        scorer = mock(Scorer.class);
        when(parser.parse("落日飛車 演唱會")).thenReturn(new ParsedQuery("落日飛車 演唱會", KEYWORDS));
    }

    private SearchBandCommand command(int k, List<String> seeds) {
        return new SearchBandCommand("落日飛車 演唱會", k, parser, crawlService, treeBuilder, rankingService, scorer, seeds,
                RelatedPageFinder.NONE);
    }

    @Test
    @SuppressWarnings("unchecked")
    void buildsOneTreePerSeedAndRanksWithParsedKeywords() {
        CrawlResult a = new CrawlResult(SEED_A, List.of(), List.of());
        CrawlResult b = new CrawlResult(SEED_B, List.of(), List.of());
        WebTree treeA = mock(WebTree.class);
        WebTree treeB = mock(WebTree.class);
        when(crawlService.getOrCrawl(SEED_A)).thenReturn(a);
        when(crawlService.getOrCrawl(SEED_B)).thenReturn(b);
        when(treeBuilder.build(a)).thenReturn(treeA);
        when(treeBuilder.build(b)).thenReturn(treeB);
        // 有提到全部實體（落日飛車）、標題不是它、也不是售票網站：依意圖調整的倍數為 1，結果不變
        RankedPage page = new RankedPage(1, SEED_A, "A", 25, 5, Map.of("演唱會", 6, "落日飛車", 1), List.of());
        when(rankingService.rank(anyList(), any(), anyInt())).thenReturn(List.of(page));

        SearchResult result = command(2, List.of(SEED_A, SEED_B)).execute();

        assertThat(result.query()).isEqualTo("落日飛車 演唱會");
        assertThat(result.keywords()).isEqualTo(KEYWORDS);
        assertThat(result.results()).containsExactly(page);
        assertThat(result.warnings()).isEmpty();

        ArgumentCaptor<List<WebTree>> trees = ArgumentCaptor.forClass(List.class);
        ArgumentCaptor<PageScorer> fn = ArgumentCaptor.forClass(PageScorer.class);
        verify(rankingService).rank(trees.capture(), fn.capture(), eq(2));
        assertThat(trees.getValue()).containsExactly(treeA, treeB);

        // 傳給 RankingService 的計分函式必須用標題和解析後的關鍵字呼叫 Scorer
        ScoreDetail detail = new ScoreDetail(3, Map.of("演唱會", 1));
        when(scorer.score("標題", "正文", KEYWORDS)).thenReturn(detail);
        assertThat(fn.getValue().score("標題", "正文")).isSameAs(detail);
    }

    @Test
    void misspelledBandNameAddsASuggestedQueryWithoutChangingTheResults() {
        String typo = "五月雪 演唱會";
        List<Keyword> keywords = List.of(new Keyword("演唱會", 3), new Keyword("五月雪", 3));
        when(parser.parse(typo)).thenReturn(new ParsedQuery(typo, keywords));
        CrawlResult a = new CrawlResult(SEED_A, List.of(), List.of());
        WebTree treeA = mock(WebTree.class);
        when(crawlService.getOrCrawl(SEED_A)).thenReturn(a);
        when(treeBuilder.build(a)).thenReturn(treeA);
        RankedPage page = new RankedPage(1, SEED_A, "A", 9, 9, Map.of("演唱會", 3), List.of());
        when(rankingService.rank(anyList(), any(), anyInt())).thenReturn(List.of(page));
        SpellingAdvisor advisor = new SpellingAdvisor(new QueryParser(WeightTable.defaults()),
                SpellingCorrector.defaults(), SpellingSuggester.NONE, WeightTable.defaults());

        SearchResult plain = new SearchBandCommand(typo, 5, parser, crawlService, treeBuilder, rankingService, scorer,
                List.of(SEED_A), RelatedPageFinder.NONE).execute();
        SearchResult hinted = new SearchBandCommand(typo, 5, parser, crawlService, treeBuilder, rankingService, scorer,
                List.of(SEED_A), RelatedPageFinder.NONE).withSpellingAdvisor(advisor).execute();

        assertThat(plain.suggestedQuery()).isNull();
        assertThat(hinted.suggestedQuery()).isEqualTo("五月天 演唱會");
        // 沒有把握（唸起來不同）：只提示，不自動改：查詢、關鍵字與結果都和沒有提示時相同
        assertThat(hinted.query()).isEqualTo(typo);
        assertThat(hinted.keywords()).isEqualTo(plain.keywords());
        assertThat(hinted.results()).isEqualTo(plain.results());
        assertThat(hinted.extraSources()).isEqualTo(plain.extraSources());
    }

    /** 用真正的解析器搜尋拼錯的查詢，種子頁的正文是 body。 */
    private SearchResult searchWithSpelling(String query, String body) {
        CrawlResult a = new CrawlResult(SEED_A, List.of(), List.of());
        when(crawlService.getOrCrawl(SEED_A)).thenReturn(a);
        when(treeBuilder.build(a)).thenReturn(new WebTree(new WebNode(SEED_A, "A", body)));
        RankedPage page = new RankedPage(1, SEED_A, "告五人", 9, 9, Map.of("告五人", 3), List.of());
        when(rankingService.rank(anyList(), any(), anyInt())).thenReturn(List.of(page));
        QueryParser realParser = new QueryParser(WeightTable.defaults());
        return new SearchBandCommand(query, 5, realParser, crawlService, treeBuilder, rankingService, scorer,
                List.of(SEED_A), RelatedPageFinder.NONE)
                .withSpellingAdvisor(new SpellingAdvisor(realParser, SpellingCorrector.defaults(),
                        SpellingSuggester.NONE, WeightTable.defaults())).execute();
    }

    @Test
    void bandNameThatSoundsRightIsSearchedWithTheCorrectName() {
        SearchResult result = searchWithSpelling("搞舞人 演唱會", "告五人 演唱會");

        assertThat(result.query()).isEqualTo("搞舞人 演唱會");
        assertThat(result.keywords()).extracting(Keyword::text).containsExactlyInAnyOrder("告五人", "演唱會");
        assertThat(result.suggestedQuery()).isNull();
        assertThat(result.warnings()).singleElement().asString().contains("告五人 演唱會", "搞舞人 演唱會", "雙引號");
    }

    @Test
    void quotedOrReallyExistingNamesAreNotReplaced() {
        SearchResult quoted = searchWithSpelling("\"搞舞人\"", "告五人");
        assertThat(quoted.keywords()).extracting(Keyword::text).containsExactly("搞舞人");
        assertThat(quoted.suggestedQuery()).isEqualTo("告五人");

        SearchResult existing = searchWithSpelling("搞舞人", "今晚演出：搞舞人舞團");
        assertThat(existing.keywords()).extracting(Keyword::text).containsExactly("搞舞人");
        assertThat(existing.suggestedQuery()).isEqualTo("告五人");
        assertThat(existing.warnings()).isEmpty();
    }

    @Test
    void correctlySpelledQueryHasNoSuggestion() {
        when(crawlService.getOrCrawl(SEED_A)).thenReturn(new CrawlResult(SEED_A, List.of(), List.of()));
        when(rankingService.rank(anyList(), any(), anyInt())).thenReturn(List.of());
        SpellingAdvisor advisor = new SpellingAdvisor(new QueryParser(WeightTable.defaults()),
                SpellingCorrector.defaults(), SpellingSuggester.NONE, WeightTable.defaults());

        SearchResult result = command(5, List.of(SEED_A)).withSpellingAdvisor(advisor).execute();

        assertThat(result.suggestedQuery()).isNull();
    }

    @Test
    void failedPagesAndBrokenSeedsBecomeWarningsInsteadOfErrors() {
        // A：根頁讀到了，但有 2 個子頁失敗；B：整個種子拋出例外
        CrawlResult a = new CrawlResult(SEED_A, List.of(), List.of("https://a.test/x", "https://a.test/y"));
        WebTree treeA = mock(WebTree.class);
        when(crawlService.getOrCrawl(SEED_A)).thenReturn(a);
        when(treeBuilder.build(a)).thenReturn(treeA);
        when(crawlService.getOrCrawl(SEED_B)).thenThrow(new IllegalStateException("boom"));
        RankedPage page = new RankedPage(1, SEED_A, "A", 3, 3, Map.of("演唱會", 1), List.of());
        when(rankingService.rank(anyList(), any(), anyInt())).thenReturn(List.of(page));

        SearchResult result = command(10, List.of(SEED_A, SEED_B)).execute();

        assertThat(result.warnings()).containsExactly("有 3 個網頁無法讀取，結果可能不完整");
        verify(rankingService).rank(eq(List.of(treeA)), any(), eq(10));
    }

    @Test
    void seedWhoseRootFailedIsSkipped() {
        // 根頁讀取失敗：pages 為空，WebTreeBuilder 回傳 null，不可把 null 交給 RankingService
        CrawlResult empty = new CrawlResult(SEED_A, List.of(), List.of(SEED_A));
        when(crawlService.getOrCrawl(SEED_A)).thenReturn(empty);
        when(treeBuilder.build(empty)).thenReturn(null);
        when(rankingService.rank(anyList(), any(), anyInt())).thenReturn(List.of());

        SearchResult result = command(10, List.of(SEED_A)).execute();

        verify(rankingService).rank(eq(List.of()), any(), eq(10));
        assertThat(result.results()).isEmpty();
        assertThat(result.warnings()).containsExactly("有 1 個網頁無法讀取，結果可能不完整");
    }

    @Test
    @SuppressWarnings("unchecked")
    void noHitsFallsBackToGeneralKeywords() {
        CrawlResult a = new CrawlResult(SEED_A, List.of(), List.of());
        WebTree treeA = mock(WebTree.class);
        when(crawlService.getOrCrawl(SEED_A)).thenReturn(a);
        when(treeBuilder.build(a)).thenReturn(treeA);
        RankedPage fallback = new RankedPage(1, SEED_A, "A", 3, 3, Map.of("演唱會", 1), List.of());
        when(rankingService.rank(anyList(), any(), anyInt())).thenReturn(List.of(), List.of(fallback));

        SearchResult result = command(10, List.of(SEED_A)).execute();

        assertThat(result.results()).containsExactly(fallback);
        assertThat(result.keywords()).isEqualTo(KEYWORDS);
        // 說明列出的是推薦內容，不是符合查詢的結果
        assertThat(result.warnings()).containsExactly("找不到和「落日飛車 演唱會」相關的內容，以下是推薦的音樂資訊");

        // 第二次排名要改用通用關鍵字計分
        ArgumentCaptor<PageScorer> fn = ArgumentCaptor.forClass(PageScorer.class);
        verify(rankingService, times(2)).rank(anyList(), fn.capture(), eq(10));
        fn.getAllValues().get(1).score("標題", "正文");
        verify(scorer).score("正文", SearchBandCommand.FALLBACK_KEYWORDS);
    }

    @Test
    void noHitsEvenWithFallbackListsSourceRoots() {
        CrawlResult a = new CrawlResult(SEED_A, List.of(), List.of());
        CrawlResult b = new CrawlResult(SEED_B, List.of(), List.of());
        WebTree treeA = new WebTree(new WebNode(SEED_A, "A 首頁", ""));
        WebTree treeB = new WebTree(new WebNode(SEED_B, "B 首頁", ""));
        when(crawlService.getOrCrawl(SEED_A)).thenReturn(a);
        when(crawlService.getOrCrawl(SEED_B)).thenReturn(b);
        when(treeBuilder.build(a)).thenReturn(treeA);
        when(treeBuilder.build(b)).thenReturn(treeB);
        when(rankingService.rank(anyList(), any(), anyInt())).thenReturn(List.of());

        SearchResult result = command(1, List.of(SEED_A, SEED_B)).execute();

        assertThat(result.results()).containsExactly(
                new RankedPage(1, SEED_A, "A 首頁", 0, 0, Map.of(), List.of()));
        assertThat(result.warnings()).containsExactly("找不到和「落日飛車 演唱會」相關的內容，以下是推薦的音樂資訊");
    }

    @Test
    void longQueriesAreShortenedInNotices() {
        assertThat(SearchBandCommand.shorten(" 落日飛車 ")).isEqualTo("落日飛車");
        assertThat(SearchBandCommand.shorten("字".repeat(30))).isEqualTo("字".repeat(30));
        // 以完整的字為單位截斷，不會把表情符號切成一半
        assertThat(SearchBandCommand.shorten("🎸".repeat(31))).isEqualTo("🎸".repeat(30) + "…");
    }

    @Test
    void invalidQueryPropagatesWithoutCrawling() {
        when(parser.parse("落日飛車 演唱會")).thenThrow(new InvalidQueryException("引號未成對"));

        assertThatThrownBy(() -> command(10, List.of(SEED_A)).execute())
                .isInstanceOf(InvalidQueryException.class)
                .hasMessage("引號未成對");
        verifyNoInteractions(crawlService, rankingService);
    }

    @Test
    void unimplementedModuleIsNotSwallowedAsWarning() {
        when(crawlService.getOrCrawl(SEED_A)).thenThrow(new UnsupportedOperationException("TODO(B)"));

        assertThatThrownBy(() -> command(10, List.of(SEED_A)).execute())
                .isInstanceOf(UnsupportedOperationException.class);
    }
}
