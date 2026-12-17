package com.group18.band.query;

import com.group18.band.model.Keyword;
import com.group18.band.model.RankedPage;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class IntentRankerTest {

    private final IntentRanker ranker = new IntentRanker(SynonymTable.defaults());
    private final QueryParser parser = new QueryParser(WeightTable.defaults());

    private QueryIntent intent(String query) {
        return QueryIntent.analyze(parser.parse(query).keywords(), WeightTable.defaults());
    }

    private static RankedPage page(int rank, String url, String title, double score, Map<String, Integer> hits) {
        return new RankedPage(rank, url, title, score, score, hits, List.of());
    }

    @Test
    void pagesAboutTheBandMoveAheadOfPagesThatOnlyMentionIt() {
        RankedPage festival = page(1, "https://w.test/festival", "大港開唱", 20, Map.of("落日飛車", 2, "演唱會", 9));
        RankedPage band = page(2, "https://w.test/band", "落日飛車", 15, Map.of("落日飛車", 4, "演唱會", 1));

        List<RankedPage> ranked = ranker.rerank(List.of(festival, band), intent("落日飛車 演唱會"), 10);

        assertThat(ranked).extracting(RankedPage::url).containsExactly("https://w.test/band", "https://w.test/festival");
        assertThat(ranked).extracting(RankedPage::rank).containsExactly(1, 2);
        // 15 × 1.5（標題有本人）；分數改成調整後的分數，ownScore 不變
        assertThat(ranked.get(0).totalScore()).isEqualTo(22.5);
        assertThat(ranked.get(0).ownScore()).isEqualTo(15.0);
        // 倍率前的總分保留下來，前端才能把倍率加成和子頁貢獻分開
        assertThat(ranked.get(0).baseScore()).isEqualTo(15.0);
    }

    @Test
    void pagesThatNeverMentionTheBandAreHalved() {
        RankedPage tickets = page(1, "https://w.test/tickets", "售票", 15, Map.of("演唱會", 40));

        assertThat(ranker.multiplier(tickets, intent("茄子蛋 演唱會"))).isEqualTo(IntentRanker.MISSING_ENTITY);
    }

    @Test
    void ticketSitesAreFavoredForLiveQueriesOnlyWhenTheyMentionTheBand() {
        RankedPage kktix = page(1, "https://vagabondfest.kktix.cc/", "售票", 10, Map.of("告五人", 2));

        assertThat(ranker.multiplier(kktix, intent("告五人 演唱會"))).isEqualTo(IntentRanker.FAVORED_SITE);
        assertThat(ranker.multiplier(kktix, intent("告五人 曲風"))).isEqualTo(1.0);
        assertThat(ranker.multiplier(kktix, intent("茄子蛋 演唱會"))).isEqualTo(IntentRanker.MISSING_ENTITY);
    }

    @Test
    void aPageThatRepeatsTheNameManyTimesIsAboutItEvenWithoutTheNameInTheTitle() {
        RankedPage festivalPage = page(1, "https://w.test/vagabond", "笨道策展有限公司", 15, Map.of("浪人祭", 28));
        RankedPage lineup = page(1, "https://w.test/lineup", "大港開唱", 20, Map.of("傷心欲絕", 6));

        assertThat(ranker.multiplier(festivalPage, intent("浪人祭"))).isEqualTo(IntentRanker.ABOUT_ENTITY);
        assertThat(ranker.coversEntity(List.of(festivalPage), intent("浪人祭"))).isTrue();
        assertThat(ranker.coversEntity(List.of(lineup), intent("傷心欲絕"))).isFalse();
    }

    @Test
    void mentionsSpreadOverManyChildPagesDoNotMakeThePageAboutTheBand() {
        // 滅火器頁自己只提到草東 2 次，但連到的其他樂團頁也各提到幾次，整棵子樹共 30 次
        RankedPage other = page(1, "https://w.test/fire", "滅火器樂團", 60, Map.of("草東沒有派對", 30));
        PageSignals root = new PageSignals(null, EventDates.Freshness.NONE, Map.of("草東沒有派對", 2));

        assertThat(ranker.multiplier(other, intent("草東沒有派對"), root)).isEqualTo(1.0);
        assertThat(ranker.coversEntity(List.of(other), intent("草東沒有派對"), Map.of(other.url(), root))).isFalse();
        // 只有子頁提到時仍算有提到，不扣分
        assertThat(ranker.multiplier(other, intent("草東沒有派對"),
                new PageSignals(null, EventDates.Freshness.NONE, Map.of()))).isEqualTo(1.0);
    }

    @Test
    void aPageNamedAfterAnotherArtistIsNotAboutTheOneItMentions() {
        RankedPage other = page(1, "https://w.test/w", "告五人 - 維基百科，自由的百科全書", 30, Map.of("周杰倫", 15));

        assertThat(ranker.multiplier(other, intent("周杰倫"))).isEqualTo(1.0);
        assertThat(ranker.coversEntity(List.of(other), intent("周杰倫"))).isFalse();
        // 標題就是告五人：搜尋告五人時算本人的頁面
        assertThat(ranker.multiplier(other, intent("告五人"))).isEqualTo(IntentRanker.ABOUT_ENTITY);
    }

    @Test
    void onlyShowbizTermsNearTheNameCount() {
        List<String> terms = List.of("演員", "電影", "歌手");
        String far = "x".repeat(200);

        assertThat(ranker.termsNear("郁方是演員，拍過電影。演員", intent("郁方").entities(), terms)).isEqualTo(2);
        assertThat(ranker.termsNear("郁方" + far + "電影 歌手", intent("郁方").entities(), terms)).isZero();
        assertThat(ranker.termsNear("電影 歌手", intent("郁方").entities(), terms)).isZero();

        RankedPage page = page(1, "https://w.test/a", "其他", 10, Map.of("郁方", 2));
        assertThat(ranker.multiplier(page, intent("郁方"), new PageSignals(null, null, null, 2)))
                .isEqualTo(IntentRanker.SHOWBIZ_PAGE);
        assertThat(ranker.multiplier(page, intent("郁方"), new PageSignals(null, null, null, 1))).isEqualTo(1.0);
        assertThat(ranker.multiplier(page, intent("郁方"), new PageSignals(null, null, null, 0)))
                .isEqualTo(IntentRanker.NOT_SHOWBIZ);
    }

    @Test
    void englishNameInTheTitleCountsAsTheBand() {
        RankedPage page = page(1, "https://w.test/en", "Sunset Rollercoaster - Wikipedia", 6, Map.of("落日飛車", 3));

        assertThat(ranker.coversEntity(List.of(page), intent("落日飛車"))).isTrue();
    }

    @Test
    void coverageOnlyLooksAtTheTopPagesAndIsTrueWithoutEntities() {
        RankedPage other = page(1, "https://w.test/a", "其他", 9, Map.of("落日飛車", 1));
        RankedPage band = page(4, "https://w.test/band", "落日飛車", 1, Map.of("落日飛車", 1));

        assertThat(ranker.coversEntity(List.of(other, other, other, band), intent("落日飛車"))).isFalse();
        assertThat(ranker.coversEntity(List.of(), intent("演唱會"))).isTrue();
    }

    @Test
    void rerankKeepsTheOriginalOrderForTiesAndCutsToK() {
        RankedPage a = page(1, "https://w.test/a", "A", 5, Map.of("演唱會", 1));
        RankedPage b = page(2, "https://w.test/b", "B", 5, Map.of("演唱會", 1));
        RankedPage c = page(3, "https://w.test/c", "C", 5, Map.of("演唱會", 1));

        List<RankedPage> ranked = ranker.rerank(List.of(a, b, c), intent("演唱會"), 2);

        assertThat(ranked).extracting(RankedPage::url).containsExactly("https://w.test/a", "https://w.test/b");
    }

    @Test
    void topKIsTakenAfterTheMultiplierSoALowScoringPageAboutTheBandSurvives() {
        // 原始分數本人排第 3；若先截斷成前 2 名再調整，就會漏掉
        RankedPage a = page(0, "https://w.test/a", "售票", 20, Map.of("演唱會", 9));
        RankedPage b = page(0, "https://w.test/b", "售票", 18, Map.of("演唱會", 9));
        RankedPage band = page(0, "https://w.test/band", "落日飛車", 12, Map.of("落日飛車", 4));

        List<RankedPage> ranked = ranker.rerank(List.of(a, b, band), intent("落日飛車 演唱會"), 2);

        assertThat(ranked).extracting(RankedPage::url).containsExactly("https://w.test/band", "https://w.test/a");
        assertThat(ranked).extracting(RankedPage::totalScore).containsExactly(18.0, 10.0);
        assertThat(ranked).extracting(RankedPage::baseScore).containsExactly(12.0, 20.0);
    }

    @Test
    void textMentionsAllAcceptsAnyNameOfTheBand() {
        List<Keyword> entities = intent("落日飛車 演唱會").entities();

        assertThat(ranker.textMentionsAll("Sunset Rollercoaster live", "tour 2026", entities)).isTrue();
        assertThat(ranker.textMentionsAll("別的樂團", "演唱會", entities)).isFalse();
        assertThat(ranker.textMentionsAll(null, null, List.of())).isTrue();
    }

    @Test
    void searchEngineRankBoostsHigherRanksMore() {
        assertThat(IntentRanker.engineMultiplier(null)).isEqualTo(1.0);
        assertThat(IntentRanker.engineMultiplier(1)).isEqualTo(1.5);
        assertThat(IntentRanker.engineMultiplier(5)).isCloseTo(1.3, org.assertj.core.data.Offset.offset(1e-9));
        assertThat(IntentRanker.engineMultiplier(15)).isCloseTo(1.15, org.assertj.core.data.Offset.offset(1e-9));
    }

    @Test
    void rerankUsesTheSearchEngineOrderToBreakCloseScores() {
        RankedPage first = page(1, "https://w.test/a", "其他", 12, Map.of("落日飛車", 2));
        RankedPage second = page(2, "https://w.test/b", "其他", 10, Map.of("落日飛車", 2));
        Map<String, PageSignals> signals = Map.of(
                "https://w.test/a", new PageSignals(15, EventDates.Freshness.NONE),
                "https://w.test/b", new PageSignals(1, EventDates.Freshness.NONE));

        List<RankedPage> ranked = ranker.rerank(List.of(first, second), intent("落日飛車"), 10, signals);

        // 12 × 1.15 = 13.8，10 × 1.5 = 15
        assertThat(ranked).extracting(RankedPage::url).containsExactly("https://w.test/b", "https://w.test/a");
    }

    @Test
    void upcomingShowsAreFavoredAndPastOnlyEventPagesDemotedForLiveQueriesOnly() {
        RankedPage tickets = page(1, "https://shop.test/x", "其他", 10, Map.of("告五人", 2));
        PageSignals upcoming = new PageSignals(null, EventDates.Freshness.UPCOMING);
        PageSignals past = new PageSignals(null, EventDates.Freshness.PAST_ONLY);

        assertThat(ranker.multiplier(tickets, intent("告五人 演唱會"), upcoming)).isEqualTo(IntentRanker.UPCOMING_EVENT);
        assertThat(ranker.multiplier(tickets, intent("告五人 演唱會"), past)).isEqualTo(IntentRanker.PAST_EVENTS_ONLY);
        // 不是找演唱會時，日期不影響排名
        assertThat(ranker.multiplier(tickets, intent("告五人 成名曲"), upcoming)).isEqualTo(1.0);
    }

    @Test
    void encyclopediaPagesAreNotDemotedForPastDates() {
        RankedPage wiki = page(1, "https://zh.wikipedia.org/zh-tw/x", "其他", 10, Map.of("告五人", 2));

        assertThat(ranker.multiplier(wiki, intent("告五人 演唱會"), new PageSignals(null, EventDates.Freshness.PAST_ONLY)))
                .isEqualTo(1.0);
    }

    @Test
    void hostIsLowerCasedAndBadUrlsGiveNull() {
        assertThat(IntentRanker.host("https://ZH.Wikipedia.org/wiki/X")).isEqualTo("zh.wikipedia.org");
        assertThat(IntentRanker.host("not a url")).isNull();
        assertThat(IntentRanker.host(null)).isNull();
    }

    @Test
    void aBandNamedOnlyInTheTitleIsStillMentioned() {
        // 售票頁的內文靠 JavaScript 產生，只有標題讀得到團名
        RankedPage tickets = page(1, "https://w.test/t", "落日飛車 2026 巡迴", 9, Map.of("演唱會", 1));
        assertThat(ranker.multiplier(tickets, intent("落日飛車 演唱會"))).isEqualTo(IntentRanker.ABOUT_ENTITY);

        // 一個團名在標題、另一個在正文：兩個都有提到，不扣分
        RankedPage both = page(1, "https://w.test/b", "落日飛車 2026 巡迴", 9, Map.of("告五人", 1));
        assertThat(ranker.multiplier(both, intent("落日飛車 告五人"))).isEqualTo(1.0);
        assertThat(ranker.multiplier(both, intent("落日飛車 茄子蛋"))).isEqualTo(IntentRanker.MISSING_ENTITY);
    }
}
