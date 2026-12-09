package com.group18.band.query;

import com.group18.band.model.Keyword;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SynonymTest {

    private final SynonymTable synonyms = SynonymTable.defaults();
    private final QueryParser parser = new QueryParser(WeightTable.defaults());
    private final Scorer scorer = new Scorer();

    @ParameterizedTest
    @CsvSource({"音樂類型,曲風", "樂風,曲風", "曲风,曲風", "代表作品,成名曲", "巡演,演唱會", "樂隊,樂團", "落日飛車,落日飛車"})
    void mapsEveryVariantToItsCanonicalTerm(String term, String canonical) {
        assertThat(synonyms.canonical(term)).isEqualTo(canonical);
    }

    @Test
    void listsLongerVariantsFirstAndLeavesUnknownTermsAlone() {
        assertThat(synonyms.variants("代表作")).containsSubsequence("代表作品", "代表作");
        assertThat(synonyms.variants("演唱會")).containsSubsequence("巡迴演唱會", "演唱會");
        assertThat(synonyms.variants("落日飛車")).containsExactly("落日飛車");
        assertThat(SynonymTable.none().variants("曲風")).containsExactly("曲風");
    }

    @Test
    void rejectsATermThatBelongsToTwoGroups() {
        assertThatThrownBy(() -> new SynonymTable(List.of(List.of("曲風", "風格"), List.of("類型", "風格"))))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("風格");
    }

    @Test
    void queryTurnsSynonymsIntoOneCanonicalKeywordWithItsWeight() {
        assertThat(parser.parse("音樂類型 曲風 樂隊").keywords())
                .containsExactly(new Keyword("曲風", 2), new Keyword("樂團", 1));
        assertThat(parser.parse("代表作品").keywords()).containsExactly(new Keyword("成名曲", 2));
    }

    @Test
    void scorerCountsAllVariantsUnderTheCanonicalKeyword() {
        var keywords = parser.parse("曲風 成名曲").keywords();
        var result = scorer.score("音樂類型：後搖滾。樂風多變，曲風前衛。代表作品〈山海〉", keywords);

        assertThat(result.hits()).containsExactly(Map.entry("成名曲", 1), Map.entry("曲風", 3));
        assertThat(result.score()).isEqualTo(1 * 2 + 3 * 2);
    }

    @Test
    void scorerWithoutSynonymsKeepsTheLiteralBehaviour() {
        var keywords = new QueryParser(WeightTable.defaults(), SynonymTable.none()).parse("曲風").keywords();
        assertThat(new Scorer(SynonymTable.none()).score("音樂類型 曲風", keywords).hits())
                .containsExactly(Map.entry("曲風", 1));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "代表作品與代表作|2",          // 「代表作品」不會再被算成「代表作」
            "巡迴演唱會、演唱會|2",        // 長詞包含短詞時只算一次
            "演唱會演唱會唱會|2",
            "無關內容|0"})
    void variantsNeverOverlapEachOther(String text, int count) {
        String term = text.startsWith("代表") ? "成名曲" : "演唱會";
        assertThat(KeywordCounter.countNonOverlapping(text, synonyms.variants(term))).isEqualTo(count);
    }

    @Test
    void countingToleratesNullInputs() {
        assertThat(KeywordCounter.countNonOverlapping(null, "曲風")).isZero();
        assertThat(KeywordCounter.countNonOverlapping("曲風", (String) null)).isZero();
        assertThat(KeywordCounter.countNonOverlapping(null, List.of("曲風"))).isZero();
        assertThat(KeywordCounter.countNonOverlapping("曲風", List.of())).isZero();
    }
}
