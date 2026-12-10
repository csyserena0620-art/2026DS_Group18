package com.group18.band.logic;

import com.group18.band.crawler.CrawlService;
import com.group18.band.model.CrawlResult;
import com.group18.band.model.CrawledPage;
import com.group18.band.model.PageContent;
import com.group18.band.model.RankedPage;
import com.group18.band.model.SearchResult;
import com.group18.band.query.QueryParser;
import com.group18.band.query.Scorer;
import com.group18.band.query.WeightTable;
import com.group18.band.rank.RankingService;
import com.group18.band.rank.WebNode;
import com.group18.band.rank.WebTree;
import com.group18.band.rank.WebTreeBuilder;
import com.group18.band.related.RelatedPageFinder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 關鍵字沒命中種子網站時，改找外部相關音樂頁面的流程。用真的 QueryParser、Scorer、RankingService，
 * 只把種子爬取與外部搜尋換成假資料，不連網。負責人：A
 */
class SearchBandCommandRelatedTest {

    private static final String SEED = "https://seed.test/";

    private CrawlService crawlService;
    private List<List<String>> finderCalls;

    @BeforeEach
    void setUp() {
        crawlService = mock(CrawlService.class);
        // 種子網站：只談演唱會，完全沒提到寶可夢
        PageContent seedPage = new PageContent(SEED, "演唱會資訊", "本週演唱會與樂團演出", List.of());
        when(crawlService.getOrCrawl(SEED)).thenReturn(
                new CrawlResult(SEED, List.of(new CrawledPage(SEED, null, 0, seedPage)), List.of()));
        finderCalls = new ArrayList<>();
    }

    private SearchResult search(String q, RelatedPageFinder finder) {
        RelatedPageFinder recording = terms -> {
            finderCalls.add(terms);
            return finder.find(terms);
        };
        return new SearchBandCommand(q, 10, new QueryParser(WeightTable.defaults()), crawlService,
                new WebTreeBuilder(), new RankingService(), new Scorer(), List.of(SEED), recording).execute();
    }

    private static WebTree page(String url, String title, String body) {
        return new WebTree(new WebNode(url, title, body));
    }

    @Test
    void unmatchedQueryShowsRelatedMusicPagesOnly() {
        RelatedPageFinder finder = terms -> List.of(
                page("https://w.test/music", "寶可夢動畫音樂列表", "寶可夢動畫的主題曲與歌曲，由多位歌手演唱。寶可夢"),
                page("https://w.test/game", "寶可夢遊戲機制", "寶可夢的屬性、招式與對戰規則"),
                page("https://w.test/other", "流行音樂", "與查詢無關的音樂條目"),
                page("https://w.test/singer", "某歌手", "這位歌手很喜歡寶可夢"));

        SearchResult result = search("寶可夢", finder);

        assertThat(finderCalls).containsExactly(List.of("寶可夢"));
        // 只留下同時提到寶可夢與音樂的頁面；分數高的排前面，名次重新從 1 編號
        assertThat(result.results()).extracting(RankedPage::url)
                .containsExactly("https://w.test/music", "https://w.test/singer");
        assertThat(result.results()).extracting(RankedPage::rank).containsExactly(1, 2);
        assertThat(result.results().get(0).hits()).containsKeys("寶可夢", "主題曲", "歌曲", "歌手");
        assertThat(result.keywords()).extracting(k -> k.text()).containsExactly("寶可夢");
        assertThat(result.warnings()).isEmpty();
    }

    @Test
    void musicContentOutranksPagesThatOnlyRepeatTheQuery() {
        String game = "寶可夢 ".repeat(300) + "遊戲中有一首歌曲";
        String music = "寶可夢 主題曲 主題曲 主題曲 歌手 歌曲 配樂 原聲帶";
        RelatedPageFinder finder = terms -> List.of(
                page("https://w.test/game", "寶可夢遊戲機制", game),
                page("https://w.test/music", "寶可夢動畫音樂列表", music));

        SearchResult result = search("寶可夢", finder);

        assertThat(result.results()).extracting(RankedPage::url)
                .containsExactly("https://w.test/music", "https://w.test/game");
        // 使用者關鍵字最多貢獻 10 分：遊戲頁 = 10 + 歌曲 2
        assertThat(result.results().get(1).totalScore()).isEqualTo(12.0);
    }

    @Test
    void noRelevantExternalPageFallsBackToPopularSeedPagesWithoutWarning() {
        RelatedPageFinder finder = terms -> List.of(page("https://w.test/game", "zzqqxx", "zzqqxx 只是一串亂碼"));

        SearchResult result = search("zzqqxx", finder);

        assertThat(result.results()).extracting(RankedPage::url).containsExactly(SEED);
        assertThat(result.warnings()).isEmpty();
    }

    @Test
    void failingFinderFallsBackToPopularSeedPages() {
        RelatedPageFinder finder = terms -> {
            throw new IllegalStateException("network down");
        };

        SearchResult result = search("寶可夢", finder);

        assertThat(result.results()).extracting(RankedPage::url).containsExactly(SEED);
        assertThat(result.warnings()).isEmpty();
    }

    @Test
    void matchingSeedPagesDoNotTriggerExternalSearch() {
        SearchResult result = search("演唱會", terms -> List.of(page("https://w.test/x", "x", "演唱會 音樂")));

        assertThat(finderCalls).isEmpty();
        assertThat(result.results()).extracting(RankedPage::url).containsExactly(SEED);
    }

    @Test
    void quotesOnlyQuerySkipsExternalSearch() {
        SearchResult result = search("\"", terms -> List.of(page("https://w.test/x", "x", "音樂")));

        assertThat(finderCalls).isEmpty();
        assertThat(result.results()).extracting(RankedPage::url).containsExactly(SEED);
    }
}
