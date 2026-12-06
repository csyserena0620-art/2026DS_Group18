package com.group18.band.query;

import com.group18.band.model.Keyword;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class QueryParserTest {

    private final QueryParser parser = new QueryParser(WeightTable.defaults());

    @Test
    void normalizesAndOrdersWithoutLosingTheOriginalQuery() {
        String raw = "  曲風\t成名曲　樂團\n演唱會  ";
        var parsed = parser.parse(raw);

        assertThat(parsed.raw()).isEqualTo(raw);
        assertThat(parsed.keywords()).containsExactly(
                new Keyword("演唱會", 3), new Keyword("成名曲", 2),
                new Keyword("曲風", 2), new Keyword("樂團", 1));
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"落日飛車 演唱會\"", "“落日飛車 演唱會”", "＂落日飛車　演唱會＂"})
    void keepsQuotedPhrasesTogether(String phrase) {
        assertThat(parser.parse(phrase + " 演唱會 \"\"").keywords()).containsExactly(
                new Keyword("演唱會", 3), new Keyword("落日飛車 演唱會", 1));
    }

    @Test
    void mergesRepeatedTermsAndCaseVariants() {
        assertThat(parser.parse("演唱會 演唱會 樂團 Ｓｕｎｓｅｔ sunset").keywords())
                .containsExactly(new Keyword("演唱會", 3), new Keyword("sunset", 1), new Keyword("樂團", 1));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"　\t\n ", "\"\"", "\"   \"", "“” \"\""})
    void rejectsQueriesWithoutTerms(String query) {
        assertThatThrownBy(() -> parser.parse(query))
                .isInstanceOf(InvalidQueryException.class).hasMessage("請輸入關鍵字");
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"落日飛車", "“落日飛車"})
    void rejectsAnUnclosedQuote(String query) {
        assertThatThrownBy(() -> parser.parse(query))
                .isInstanceOf(InvalidQueryException.class).hasMessage("引號未成對");
    }

    @Test
    void appliesTheTermLimitBeforeDeduplication() {
        assertThat(parser.parse("a b c d e f g h i j").keywords()).hasSize(10);
        assertThatThrownBy(() -> parser.parse("a b c d e f g h i j a"))
                .isInstanceOf(InvalidQueryException.class).hasMessageContaining("10");
    }

    @Test
    void countsUnicodeCharactersForTheLengthLimit() {
        String term = "𠮷".repeat(50);
        assertThat(parser.parse(term).keywords()).containsExactly(new Keyword(term, 1));
        assertThatThrownBy(() -> parser.parse(term + "𠮷"))
                .isInstanceOf(InvalidQueryException.class).hasMessageContaining("50");
    }
}
