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

        assertThat(result.score()).isEqualTo(3);
        assertThat(result.hits()).containsExactly(Map.entry("band", 2), Map.entry("sunset band", 1));
    }

    @Test
    void returnsZeroWithoutHits() {
        List<Keyword> keywords = parser.parse("曲風").keywords();
        assertThat(scorer.score("今日消息", keywords).score()).isZero();
        assertThat(scorer.score(null, keywords).hits()).isEmpty();
        assertThat(scorer.score("曲風", List.of()).hits()).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"演唱會演唱會唱會,唱會,3", "aaaa,aa,2", "aaa,aa,1", "xyz,a,0", "abc,'',0"})
    void countsOnlyNonOverlappingOccurrences(String text, String term, int count) {
        assertThat(KeywordCounter.countNonOverlapping(text, term)).isEqualTo(count);
    }
}
