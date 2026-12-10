package com.group18.band.query;

import com.group18.band.model.Keyword;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ScorerTest {

    private final QueryParser parser = new QueryParser(WeightTable.defaults());
    private final Scorer scorer = new Scorer();

    @Test
    void scoresTheTwoWorkedExamplesAndKeepsKeywordOrder() {
        var keywords = parser.parse("演唱會 成名曲 曲風 樂團").keywords();
        var pageA = scorer.score("演唱會、演唱會、成名曲、樂團、樂團、樂團", keywords);
        var pageB = scorer.score("演唱會、曲風、曲風、樂團、樂團", keywords);

        assertThat(pageA.score()).isEqualTo(11);
        assertThat(pageA.hits()).containsExactly(
                Map.entry("演唱會", 2), Map.entry("成名曲", 1), Map.entry("樂團", 3));
        assertThat(pageB.score()).isEqualTo(9);
        assertThat(pageB.hits()).containsExactly(
                Map.entry("演唱會", 1), Map.entry("曲風", 2), Map.entry("樂團", 2));
    }

    @Test
    void normalizesBodyAndCountsEachPhraseAndWordIndependently() {
        var keywords = parser.parse("\"Sunset Band\" Band").keywords();
        var result = scorer.score("ＳＵＮＳＥＴ　BAND and band", keywords);

        assertThat(result.score()).isEqualTo(9);
        assertThat(result.hits()).containsExactly(Map.entry("band", 2), Map.entry("sunset band", 1));
    }

    @Test
    void bandNamePageOutscoresAPageThatOnlyRepeatsConcert() {
        var keywords = parser.parse("落日飛車 演唱會").keywords();
        var bandPage = scorer.score("落日飛車、落日飛車、落日飛車、演唱會", keywords);
        var concertPage = scorer.score("演唱會、演唱會、演唱會", keywords);

        assertThat(bandPage.score()).isEqualTo(12);
        assertThat(concertPage.score()).isEqualTo(9);
    }

    @Test
    void returnsZeroWithoutHits() {
        List<Keyword> keywords = parser.parse("曲風").keywords();
        assertThat(scorer.score("今日消息", keywords).score()).isZero();
        assertThat(scorer.score(null, keywords).hits()).isEmpty();
        assertThat(scorer.score("曲風", List.of()).hits()).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"演唱會演唱會唱會,唱會,3", "哈哈哈哈,哈哈,2", "哈哈哈,哈哈,1", "xyz,a,0", "abc,'',0"})
    void countsOnlyNonOverlappingOccurrences(String text, String term, int count) {
        assertThat(KeywordCounter.countNonOverlapping(text, term)).isEqualTo(count);
    }

    @ParameterizedTest
    @CsvSource({
            "'indie band, band!',band,2", "my husband,band,0", "bandwidth,band,0", "band2 band,band,1",
            "落日飛車band巡演,band,1", "滅火器樂團,樂團,1", "the sunset band live,sunset band,1"})
    void matchesWholeEnglishWordsButChineseSubstrings(String text, String term, int count) {
        assertThat(KeywordCounter.countNonOverlapping(text, term)).isEqualTo(count);
        assertThat(KeywordCounter.countNonOverlapping(text, List.of(term, "zzz"))).isEqualTo(count);
    }

    @Test
    void countsAtMostFiveHitsPerKeywordButReportsTheRawCount() {
        var keywords = parser.parse("演唱會").keywords();
        var result = scorer.score("演唱會".repeat(40), keywords);

        assertThat(result.score()).isEqualTo(Scorer.MAX_COUNTED_HITS * 3);
        assertThat(result.hits()).containsExactly(Map.entry("演唱會", 40));
    }

    @Test
    void titleBonusGoesOnceToTermsOutsideTheWeightTable() {
        var keywords = parser.parse("落日飛車 演唱會").keywords();
        // 標題有兩次落日飛車也只加一次 2 × 3；演唱會在權重表內，不加標題分
        var result = scorer.score("落日飛車 落日飛車 演唱會", "落日飛車、演唱會", keywords);

        assertThat(result.score()).isEqualTo(1 * 3 + 1 * 3 + 2 * 3);
        assertThat(result.hits()).containsExactly(Map.entry("演唱會", 1), Map.entry("落日飛車", 1));
        assertThat(scorer.score("落日飛車", "", keywords).score()).isEqualTo(6);
        assertThat(scorer.score(null, "落日飛車", keywords).score()).isEqualTo(3);
    }

    @Test
    void proposalRulesUseLiteralMatchingWithoutCapTitleBonusOrSynonyms() {
        ScoringRules rules = ScoringRules.PROPOSAL;
        var keywords = rules.queryParser().parse("落日飛車 band 曲風").keywords();
        // 其餘詞權重 1；沒有同義詞，所以「音樂類型」不算曲風
        assertThat(keywords).containsExactly(
                new Keyword("曲風", 2), new Keyword("band", 1), new Keyword("落日飛車", 1));

        var result = rules.scorer().score("落日飛車", "落日飛車".repeat(8) + " husband 音樂類型", keywords);

        // 8 次全算、標題不加分、band 會算到 husband 裡
        assertThat(result.score()).isEqualTo(8 * 1 + 1 * 1);
        assertThat(result.hits()).containsExactly(Map.entry("band", 1), Map.entry("落日飛車", 8));
    }

    @Test
    void scoringRulesAreChosenByName() {
        assertThat(ScoringRules.named("Proposal")).isSameAs(ScoringRules.PROPOSAL);
        assertThat(ScoringRules.named(" optimized ")).isSameAs(ScoringRules.OPTIMIZED);
        assertThat(ScoringRules.named("")).isSameAs(ScoringRules.OPTIMIZED);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> ScoringRules.named("idf"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
