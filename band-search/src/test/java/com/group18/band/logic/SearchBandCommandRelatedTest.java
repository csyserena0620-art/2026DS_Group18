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
import com.group18.band.model.Keyword;
import com.group18.band.related.RelatedPageFinder;
import com.group18.band.related.Topic;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 關鍵字沒命中種子網站時，改找外部相關音樂／演藝頁面（必要時拆字）的流程。用真的 QueryParser、Scorer、RankingService，
 * 只把種子爬取與外部搜尋換成假資料，不連網。負責人：A
 */
class SearchBandCommandRelatedTest {

    private static final String SEED = "https://seed.test/";

    private CrawlService crawlService;
    /** 每次外部搜尋記成「主題 關鍵字清單」，例如 "MUSIC [寶可夢]"。 */
    private List<String> finderCalls;

    @BeforeEach
    void setUp() {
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
        // 種子網站：只談演唱會，完全沒提到寶可夢
        PageContent seedPage = new PageContent(SEED, "演唱會資訊", "本週演唱會與樂團演出", List.of());
        when(crawlService.getOrCrawl(SEED)).thenReturn(
                new CrawlResult(SEED, List.of(new CrawledPage(SEED, null, 0, seedPage)), List.of()));
        finderCalls = new ArrayList<>();
    }

    private SearchResult search(String q, RelatedPageFinder finder) {
        RelatedPageFinder recording = (terms, topic) -> {
            finderCalls.add(topic + " " + terms);
            return finder.find(terms, topic);
        };
        return new SearchBandCommand(q, 10, new QueryParser(WeightTable.defaults()), crawlService,
                new WebTreeBuilder(), new RankingService(), new Scorer(), List.of(SEED), recording).execute();
    }

    private static WebTree page(String url, String title, String body) {
        return new WebTree(new WebNode(url, title, body));
    }

    private SearchResult extendedSearch(String q, RelatedPageFinder finder) {
        return new SearchBandCommand(q, 10, new QueryParser(WeightTable.defaults()), crawlService,
                new WebTreeBuilder(), new RankingService(), new Scorer(), List.of(SEED), finder, true).execute();
    }

    @Test
    void extendedModeRanksSearchedPagesTogetherWithTheSeeds() {
        RelatedPageFinder finder = (terms, topic) -> List.of(
                page("https://w.test/band", "茄子蛋", "茄子蛋 演唱會 茄子蛋"),
                page(SEED, "重複的種子", "演唱會"));

        SearchResult result = extendedSearch("茄子蛋 演唱會", finder);

        // 外部頁面和種子一起排名；和種子重複的網址不再加入
        assertThat(result.extraSources()).containsExactly("https://w.test/band");
        assertThat(result.results()).extracting(RankedPage::url).containsExactly("https://w.test/band", SEED);
    }

    @Test
    void extendedModeFallsBackToSeedsWhenTheSearchFails() {
        RelatedPageFinder failing = (terms, topic) -> {
            throw new IllegalStateException("offline");
        };

        SearchResult result = extendedSearch("演唱會", failing);

        assertThat(result.extraSources()).isEmpty();
        assertThat(result.results()).extracting(RankedPage::url).containsExactly(SEED);
    }

    @Test
    void baselineModeNeverAddsSearchedPages() {
        SearchResult result = search("演唱會", (terms, topic) -> List.of(page("https://w.test/x", "X", "演唱會")));

        assertThat(finderCalls).isEmpty();
        assertThat(result.extraSources()).isEmpty();
    }

    /** 種子只是順便提到某個樂團（例如音樂祭演出名單）。 */
    private void seedMentions(String title, String body) {
        PageContent seedPage = new PageContent(SEED, title, body, List.of());
        when(crawlService.getOrCrawl(SEED)).thenReturn(
                new CrawlResult(SEED, List.of(new CrawledPage(SEED, null, 0, seedPage)), List.of()));
    }

    @Test
    void seedsThatOnlyMentionTheBandTriggerAnExternalSearchForTheBandItself() {
        seedMentions("大港開唱", "演出名單：茄子蛋、告五人、滅火器。演唱會 演唱會 演唱會");
        RelatedPageFinder finder = (terms, topic) -> List.of(
                page("https://w.test/eggplant", "茄子蛋 - 維基百科", "茄子蛋是台灣樂團，曾舉辦演唱會"),
                page("https://w.test/other", "別的樂團演唱會", "演唱會 演唱會 售票"));

        SearchResult result = search("茄子蛋 演唱會", finder);

        // 只用實體＋演出主題搜尋；沒提到茄子蛋的外部頁面不加入。只找到 1 個本人頁面，所以再搜一輪
        assertThat(finderCalls).containsExactly("LIVE [茄子蛋]", "MUSIC [茄子蛋]");
        assertThat(result.extraSources()).containsExactly("https://w.test/eggplant");
        assertThat(result.results()).extracting(RankedPage::url).containsExactly("https://w.test/eggplant", SEED);
    }

    @Test
    void secondRoundIsMergedWithoutDuplicatesAndRanksBehindTheFirst() {
        seedMentions("大港開唱", "演出名單：茄子蛋、告五人");
        RelatedPageFinder finder = (terms, topic) -> topic == Topic.LIVE
                ? List.of(page("https://w.test/live?utm_source=x", "現場消息", "茄子蛋 演唱會"))
                : List.of(page("http://w.test/live", "現場消息（轉址）", "茄子蛋 演唱會"),
                        page("https://w.test/wiki", "樂團介紹", "茄子蛋 演唱會"),
                        page("https://w.test/noise", "別的樂團", "演唱會 音樂"));

        SearchResult result = search("茄子蛋 演唱會", finder);

        // 兩輪找到的同一頁（只差追蹤參數與 http／https）只留一筆，沒提到本人的不加入
        assertThat(result.extraSources()).containsExactly("https://w.test/live?utm_source=x", "https://w.test/wiki");
        // 內容相同時，第一輪的第 1 名排在第二輪的結果前面
        assertThat(result.results()).extracting(RankedPage::url)
                .containsExactly("https://w.test/live?utm_source=x", "https://w.test/wiki", SEED);
    }

    @Test
    void wikipediaRedirectWithTheOtherScriptInItsTitleIsTheSamePage() {
        // 「喜相逢」轉址到「茄子蛋」：網址不同，標題只差維基百科後綴的繁簡寫法
        List<WebTree> pages = List.of(
                page("https://zh.wikipedia.org/zh-tw/茄子蛋", "茄子蛋 - 維基百科，自由的百科全書", "茄子蛋 演唱會 音樂"),
                page("https://zh.wikipedia.org/wiki/喜相逢", "茄子蛋 - 维基百科，自由的百科全书", "茄子蛋 演唱會 音樂"),
                page("https://music.test/band", "茄子蛋", "茄子蛋 演唱會 音樂"));
        String[] expected = {"https://zh.wikipedia.org/zh-tw/茄子蛋", "https://music.test/band"};

        // 和種子一起排名
        seedMentions("大港開唱", "演出名單：茄子蛋");
        assertThat(search("茄子蛋 演唱會", (terms, topic) -> pages).extraSources()).containsExactly(expected);

        // 種子沒命中，只列外部結果（兩個維基網址同分，留哪一個都可以）
        seedMentions("其他", "今日消息");
        assertThat(search("茄子蛋 演唱會", (terms, topic) -> pages).results()).hasSize(2)
                .extracting(RankedPage::url).contains("https://music.test/band");
    }

    @Test
    void unknownPersonIsSearchedAsAnEntertainerAndShowbizPagesComeFirst() {
        // 種子頁剛好提到同名（林郁安）的政治人物；用音樂只找到一則社會新聞
        seedMentions("大港開唱", "林郁安批評樂團主唱");
        RelatedPageFinder finder = (terms, topic) -> topic == Topic.ENTERTAINMENT
                ? List.of(page("https://w.test/actor", "郁安 作品列表", "郁安是台灣女演員，主演多部電影。郁安 郁安"))
                : List.of(page("https://w.test/news", "郁安談社會案件", "郁安 郁安 郁安 今天到法院旁聽"));

        SearchResult result = search("郁安", finder);

        assertThat(finderCalls).containsExactly("MUSIC [郁安]", "ENTERTAINMENT [郁安]");
        assertThat(result.results()).extracting(RankedPage::url)
                .containsExactly("https://w.test/actor", "https://w.test/news", SEED);
    }

    @Test
    void enoughPagesInTheFirstRoundSkipTheSecond() {
        seedMentions("大港開唱", "演出名單：茄子蛋。演唱會");
        search("茄子蛋 演唱會", (terms, topic) -> List.of(page("https://w.test/1", "一", "茄子蛋"),
                page("https://w.test/2", "二", "茄子蛋"), page("https://w.test/3", "三", "茄子蛋")));

        assertThat(finderCalls).containsExactly("LIVE [茄子蛋]");
    }

    @Test
    void queriesWithoutAnIntentWordNeverSearchTwiceWithTheSameWords() {
        seedMentions("大港開唱", "演出名單：茄子蛋");
        search("茄子蛋", (terms, topic) -> List.of());

        assertThat(finderCalls).containsExactly("MUSIC [茄子蛋]");
    }

    @Test
    void failingSecondRoundKeepsTheFirstRoundPages() {
        seedMentions("大港開唱", "演出名單：茄子蛋。演唱會");
        SearchResult result = search("茄子蛋 演唱會", (terms, topic) -> {
            if (topic == Topic.MUSIC) {
                throw new IllegalStateException("quota");
            }
            return List.of(page("https://w.test/1", "茄子蛋", "茄子蛋"));
        });

        assertThat(result.extraSources()).containsExactly("https://w.test/1");
    }

    @Test
    void externalSearchIsNeverCalledMoreThanFourTimes() {
        List<String> calls = new ArrayList<>();
        extendedSearch("郁安 演出", (terms, topic) -> {
            calls.add(topic + " " + terms);
            return List.of();
        });

        // 延伸模式第一輪沒找到時不搜第二輪，後面還有三層備援
        assertThat(calls).hasSizeLessThanOrEqualTo(4);
    }

    @Test
    void seedsAboutTheBandDoNotTriggerAnExternalSearch() {
        seedMentions("落日飛車 - 維基百科", "落日飛車是台灣樂團");

        SearchResult result = search("落日飛車 演唱會", (terms, topic) -> List.of(page("https://w.test/x", "落日飛車", "落日飛車")));

        assertThat(finderCalls).isEmpty();
        assertThat(result.extraSources()).isEmpty();
        assertThat(result.results()).extracting(RankedPage::url).containsExactly(SEED);
    }

    @Test
    void extendedModeSearchesWithTheIntentTopic() {
        List<String> calls = new ArrayList<>();
        RelatedPageFinder finder = (terms, topic) -> {
            calls.add(topic + " " + terms);
            return List.of();
        };

        extendedSearch("告五人 成名曲", finder);

        // 第一次是延伸模式的搜尋；之後是種子完全沒命中時原本的後備流程
        assertThat(calls).first().isEqualTo("SONG [告五人]");
    }

    @Test
    void searchEngineOrderIsUsedWhenRankingExternalPages() {
        seedMentions("大港開唱", "演出名單：茄子蛋");
        // 兩頁關鍵字分數相同；搜尋引擎排第 1 的應該排前面
        RelatedPageFinder finder = (terms, topic) -> List.of(
                page("https://w.test/first", "茄子蛋專訪", "茄子蛋 茄子蛋"),
                page("https://w.test/second", "茄子蛋介紹", "茄子蛋 茄子蛋"));

        SearchResult result = search("茄子蛋", finder);

        assertThat(result.results()).extracting(RankedPage::url)
                .startsWith("https://w.test/first", "https://w.test/second");
    }

    @Test
    void externalPagesWithTheSameTitleAreAddedOnlyOnce() {
        seedMentions("大港開唱", "演出名單：美秀集團");
        RelatedPageFinder finder = (terms, topic) -> List.of(
                page("https://w.test/band", "美秀集團 - 維基百科", "美秀集團"),
                page("https://w.test/song-redirect", "美秀集團 - 維基百科", "美秀集團"));

        SearchResult result = search("美秀集團", finder);

        assertThat(result.extraSources()).containsExactly("https://w.test/band");
    }

    @Test
    void upcomingShowsComeFirstForLiveQueries() {
        String seed2 = "https://seed2.test/";
        PageContent past = new PageContent(SEED, "售票 A", "告五人 演唱會 2025/03/01", List.of());
        PageContent upcoming = new PageContent(seed2, "售票 B", "告五人 演唱會 2027/01/10", List.of());
        when(crawlService.getOrCrawl(SEED)).thenReturn(
                new CrawlResult(SEED, List.of(new CrawledPage(SEED, null, 0, past)), List.of()));
        when(crawlService.getOrCrawl(seed2)).thenReturn(
                new CrawlResult(seed2, List.of(new CrawledPage(seed2, null, 0, upcoming)), List.of()));

        SearchResult result = new SearchBandCommand("告五人 演唱會", 10, new QueryParser(WeightTable.defaults()),
                crawlService, new WebTreeBuilder(), new RankingService(), new Scorer(), List.of(SEED, seed2),
                RelatedPageFinder.NONE, false, java.time.LocalDate.of(2026, 12, 9)).execute();

        assertThat(result.results()).extracting(RankedPage::url).containsExactly(seed2, SEED);
    }

    @Test
    void topicFollowsTheIntent() {
        assertThat(SearchBandCommand.topicOf(com.group18.band.query.SearchIntent.LIVE)).isEqualTo(Topic.LIVE);
        assertThat(SearchBandCommand.topicOf(com.group18.band.query.SearchIntent.SONG)).isEqualTo(Topic.SONG);
        assertThat(SearchBandCommand.topicOf(com.group18.band.query.SearchIntent.STYLE)).isEqualTo(Topic.STYLE);
        assertThat(SearchBandCommand.topicOf(com.group18.band.query.SearchIntent.GENERAL)).isEqualTo(Topic.MUSIC);
    }

    @Test
    void unmatchedQueryShowsRelatedMusicPagesOnly() {
        RelatedPageFinder finder = (terms, topic) -> List.of(
                page("https://w.test/music", "寶可夢動畫音樂列表", "寶可夢動畫的主題曲與歌曲，由多位歌手演唱。寶可夢"),
                page("https://w.test/game", "寶可夢遊戲機制", "寶可夢的屬性、招式與對戰規則"),
                page("https://w.test/other", "流行音樂", "與查詢無關的音樂條目"),
                page("https://w.test/singer", "某歌手", "這位歌手很喜歡寶可夢"));

        SearchResult result = search("寶可夢", finder);

        // 音樂頁面不到 3 個，又不是名單裡的樂團或歌手：再找一次演藝頁面
        assertThat(finderCalls).containsExactly("MUSIC [寶可夢]", "ENTERTAINMENT [寶可夢]");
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
        RelatedPageFinder finder = (terms, topic) -> List.of(
                page("https://w.test/game", "寶可夢遊戲機制", game),
                page("https://w.test/music", "寶可夢動畫音樂列表", music));

        SearchResult result = search("寶可夢", finder);

        assertThat(result.results()).extracting(RankedPage::url)
                .containsExactly("https://w.test/music", "https://w.test/game");
        // 使用者關鍵字最多貢獻 10 分：遊戲頁 = 10 + 歌曲 2
        assertThat(result.results().get(1).ownScore()).isEqualTo(12.0);
    }

    @Test
    void noRelevantExternalPageFallsBackToPopularSeedPagesAndSaysSo() {
        RelatedPageFinder finder = (terms, topic) -> List.of(page("https://w.test/game", "zzqqxx", "zzqqxx 只是一串亂碼"));

        SearchResult result = search("zzqqxx", finder);

        assertThat(result.results()).extracting(RankedPage::url).containsExactly(SEED);
        assertThat(result.warnings()).containsExactly("找不到和「zzqqxx」相關的內容，以下是推薦的音樂資訊");
    }

    @Test
    void failingFinderFallsBackToPopularSeedPages() {
        RelatedPageFinder finder = (terms, topic) -> {
            throw new IllegalStateException("network down");
        };

        SearchResult result = search("寶可夢", finder);

        assertThat(result.results()).extracting(RankedPage::url).containsExactly(SEED);
        assertThat(result.warnings()).containsExactly("找不到和「寶可夢」相關的內容，以下是推薦的音樂資訊");
    }

    @Test
    void matchingSeedPagesDoNotTriggerExternalSearch() {
        SearchResult result = search("演唱會", (terms, topic) -> List.of(page("https://w.test/x", "x", "演唱會 音樂")));

        assertThat(finderCalls).isEmpty();
        assertThat(result.results()).extracting(RankedPage::url).containsExactly(SEED);
    }

    @Test
    void quotesOnlyQuerySkipsExternalSearch() {
        SearchResult result = search("\"", (terms, topic) -> List.of(page("https://w.test/x", "x", "音樂")));

        assertThat(finderCalls).isEmpty();
        assertThat(result.results()).extracting(RankedPage::url).containsExactly(SEED);
    }

    @Test
    void entertainmentPagesAreTheSecondChoiceWhenNoMusicPageMatches() {
        RelatedPageFinder finder = (terms, topic) -> topic == Topic.MUSIC
                ? List.of(page("https://w.test/news", "新聞", "郁安 今天的新聞"))
                : List.of(page("https://w.test/actor", "郁安", "郁安是台灣女演員，出道多年"),
                        page("https://w.test/food", "美食", "郁安 喜歡的餐廳"));

        SearchResult result = search("郁安", finder);

        assertThat(finderCalls).containsExactly("MUSIC [郁安]", "ENTERTAINMENT [郁安]");
        assertThat(result.results()).extracting(RankedPage::url).containsExactly("https://w.test/actor");
        assertThat(result.results().get(0).hits()).containsKeys("郁安", "演員", "出道");
    }

    @Test
    void fewMusicPagesAboutAnUnknownPersonAreRankedTogetherWithEntertainmentPages() {
        RelatedPageFinder finder = (terms, topic) -> topic == Topic.MUSIC
                ? List.of(page("https://w.test/news", "郁安談社會案件",
                        "郁安 ".repeat(5) + "到法院旁聽。" + "案情".repeat(60) + "延伸閱讀：歌曲 歌手 專輯"))
                : List.of(page("https://w.test/actor", "郁安 - 百科", "郁安是台灣女演員，主演多部電影與電視劇"));

        SearchResult result = search("郁安", finder);

        assertThat(finderCalls).containsExactly("MUSIC [郁安]", "ENTERTAINMENT [郁安]");
        assertThat(result.results()).extracting(RankedPage::url)
                .containsExactly("https://w.test/actor", "https://w.test/news");
    }

    @Test
    void enoughMusicPagesSkipTheEntertainmentSearch() {
        RelatedPageFinder finder = (terms, topic) -> List.of(
                page("https://w.test/song", "郁安 1", "郁安 的歌曲與專輯 歌手"),
                page("https://w.test/song2", "郁安 2", "郁安 的歌曲與專輯"),
                page("https://w.test/song3", "郁安 3", "郁安 的歌曲"));

        SearchResult result = search("郁安", finder);

        assertThat(finderCalls).containsExactly("MUSIC [郁安]");
        assertThat(result.results()).extracting(RankedPage::url).hasSize(3).startsWith("https://w.test/song");
    }

    @Test
    void splitsChineseKeywordIntoCharactersAsTheLastExternalTry() {
        RelatedPageFinder finder = (terms, topic) -> terms.size() == 2
                ? List.of(page("https://w.test/fang", "安大同", "安大同是歌手與演員"),
                        page("https://w.test/place", "地名", "郁 安 都是常見的字"))
                : List.of();

        SearchResult result = search("郁安", finder);

        assertThat(finderCalls).containsExactly("MUSIC [郁安]", "ENTERTAINMENT [郁安]", "ENTERTAINMENT [郁, 安]");
        assertThat(result.results()).extracting(RankedPage::url).containsExactly("https://w.test/fang");
        assertThat(result.warnings()).containsExactly("找不到完全符合「郁安」的內容，以下只有部分文字相符");
    }

    @Test
    void splitSearchNeedsAtLeastHalfOfTheCharacters() {
        // 「木柵動物園」拆成 5 個字：只提到「物」的演員條目不算，要提到 3 個字以上
        RelatedPageFinder finder = (terms, topic) -> terms.size() == 5
                ? List.of(page("https://w.test/actor", "演員", "演員是表演的人物"),
                        page("https://w.test/zoo", "動物園演唱會", "木柵動物園舉辦演唱會，多位歌手演出"))
                : List.of();

        SearchResult result = search("木柵動物園", finder);

        assertThat(result.results()).extracting(RankedPage::url).containsExactly("https://w.test/zoo");
    }

    @Test
    void duplicatePagesAreShownOnlyOnce() {
        // 同一頁的鏡像站（標題相同、網址不同）與重複的網址都只留分數最高的一筆
        RelatedPageFinder finder = (terms, topic) -> List.of(
                page("https://cn.test/song", "喵喵之歌", "寶可夢 主題曲 歌曲"),
                page("https://tw.test/song", " 喵喵之歌 ", "寶可夢 主題曲"),
                page("https://w.test/list", "寶可夢動畫音樂列表", "寶可夢 音樂"),
                page("https://w.test/list", "寶可夢動畫音樂列表（舊）", "寶可夢 音樂"));

        SearchResult result = search("寶可夢", finder);

        assertThat(result.results()).extracting(RankedPage::url)
                .containsExactly("https://cn.test/song", "https://w.test/list");
        assertThat(result.results()).extracting(RankedPage::rank).containsExactly(1, 2);
    }

    @Test
    void wikipediaVariantUrlsCountAsTheSamePage() {
        // 同一個維基百科條目的繁體／簡體／手機版網址，標題也可能一繁一簡
        RelatedPageFinder finder = (terms, topic) -> List.of(
                page("https://zh.wikipedia.org/zh-hant/%E9%83%81%E8%8A%B3", "郁芳 - 維基百科", "郁芳 演員 演員 主持人"),
                page("https://zh.wikipedia.org/wiki/郁芳", "郁芳 - 维基百科", "郁芳 演員 主持人"),
                page("https://zh.m.wikipedia.org/zh-tw/%E9%83%81%E8%8A%B3", "郁芳（手機版）", "郁芳 演員"),
                page("https://baike.test/郁芳", "郁芳 百科", "郁芳 演員"));

        SearchResult result = search("郁芳", finder);

        assertThat(result.results()).extracting(RankedPage::url)
                .containsExactly("https://zh.wikipedia.org/zh-hant/%E9%83%81%E8%8A%B3", "https://baike.test/郁芳");
    }

    @Test
    void urlKeyNormalizesEncodingTrailingSlashAndWikipediaVariants() {
        assertThat(SearchBandCommand.urlKey("https://zh.wikipedia.org/zh-tw/%E9%83%81%E8%8A%B3"))
                .isEqualTo(SearchBandCommand.urlKey("https://zh.m.wikipedia.org/wiki/郁芳/"))
                .isEqualTo("https://zh.wikipedia.org/wiki/郁芳");
        assertThat(SearchBandCommand.urlKey("https://a.test/x?q=a+b")).isEqualTo("https://a.test/x?q=a+b");
        assertThat(SearchBandCommand.urlKey("https://a.test/%zz")).isEqualTo("https://a.test/%zz");
        assertThat(SearchBandCommand.urlKey("http://a.test/x?utm_source=fb&id=7&fbclid=abc#top"))
                .isEqualTo("https://a.test/x?id=7");
        assertThat(SearchBandCommand.urlKey("https://a.test/?gclid=1")).isEqualTo("https://a.test");
        // 參數值裡編碼過的 & 不是分隔符號
        assertThat(SearchBandCommand.urlKey("https://a.test/x?q=r%26b")).isEqualTo("https://a.test/x?q=r&b");
    }

    @Test
    void latinKeywordsAreNotSplitIntoLetters() {
        search("zzqqxx", (terms, topic) -> List.of());

        assertThat(finderCalls).containsExactly("MUSIC [zzqqxx]", "ENTERTAINMENT [zzqqxx]");
    }

    @Test
    void splitCharactersKeepsOnlyCjkCharactersOfMultiCharacterKeywords() {
        List<Keyword> split = SearchBandCommand.splitCharacters(List.of(
                new Keyword("郁方", 3), new Keyword("方", 1), new Keyword("abc", 1), new Keyword("ポケ", 2)));

        // 「方」本來就是關鍵字，不重複；英文不拆；日文假名照拆
        assertThat(split).containsExactly(new Keyword("郁", 3), new Keyword("ポ", 2), new Keyword("ケ", 2));
        assertThat(SearchBandCommand.splitCharacters(List.of(new Keyword("郁", 1)))).isEmpty();
    }

    @Test
    void relatedPagesWithTheQueryOnlyInTheTitleAreKept() {
        SearchResult result = search("寶可夢", (terms, topic) -> List.of(
                page("https://w.test/title", "寶可夢動畫", "主題曲與歌手介紹"),
                page("https://w.test/other", "其他動畫", "主題曲與歌手介紹")));

        assertThat(result.results()).extracting(RankedPage::url).containsExactly("https://w.test/title");
    }

    /** 別人的演唱會頁只提到一次這個名字，但音樂詞很多。 */
    private static WebTree concertMentioning(String name, int i) {
        return page("https://w.test/gem" + i, "鄧紫棋演唱會 " + i, "鄧紫棋 演唱會 歌手 歌曲 專輯 主題曲 音樂 ".repeat(8)
                + "內容".repeat(60) + name + "內容".repeat(60));
    }

    @Test
    void knownEntertainersAreSearchedAsEntertainersUnderEitherStageName() {
        for (String name : List.of("郁方", "郁芳")) {
            finderCalls.clear();
            SearchResult result = search(name, (terms, topic) -> topic == Topic.ENTERTAINMENT
                    ? List.of(concertMentioning("郁方", 1), page("https://w.test/actor", "郁芳 - 維基百科", "郁方，前藝名郁芳，台灣女演員、主持人"))
                    : List.of(concertMentioning("郁方", 1), concertMentioning("郁方", 2), concertMentioning("郁方", 3)));

            assertThat(finderCalls).containsExactly("ENTERTAINMENT [郁方]");
            assertThat(result.results().get(0).url()).isEqualTo("https://w.test/actor");
        }
    }

    @Test
    void knownEntertainersWinEvenWhenASeedMentionsSomeoneWithASimilarName() {
        seedMentions("大港開唱", "林郁方批評樂團主唱");

        SearchResult result = search("郁方", (terms, topic) -> List.of(concertMentioning("郁方", 1),
                page("https://w.test/actor", "郁芳 - 維基百科", "郁方，前藝名郁芳，台灣女演員、主持人")));

        assertThat(finderCalls).containsExactly("ENTERTAINMENT [郁方]");
        assertThat(result.results().get(0).url()).isEqualTo("https://w.test/actor");
    }
}
