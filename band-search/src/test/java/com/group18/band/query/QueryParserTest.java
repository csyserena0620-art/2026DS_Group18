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
                new Keyword("演唱會", 3), new Keyword("落日飛車 演唱會", 3));
    }

    @Test
    void mergesRepeatedTermsAndCaseVariants() {
        assertThat(parser.parse("演唱會 演唱會 樂團 Ｓｕｎｓｅｔ sunset").keywords())
                .containsExactly(new Keyword("sunset", 3), new Keyword("演唱會", 3), new Keyword("樂團", 1));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"　\t\n "})
    void rejectsBlankQueries(String query) {
        assertThatThrownBy(() -> parser.parse(query))
                .isInstanceOf(InvalidQueryException.class).hasMessage("請輸入關鍵字");
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"", "\"\"", "\"   \"", "“” \"\"", "＂"})
    void quotesOnlyGiveNoKeywordsInsteadOfAnError(String query) {
        var parsed = parser.parse(query);
        assertThat(parsed.raw()).isEqualTo(query);
        assertThat(parsed.keywords()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"落日飛車 演唱會", "“落日飛車 演唱會"})
    void treatsAnUnclosedQuoteAsClosedAtTheEnd(String query) {
        assertThat(parser.parse(query).keywords()).containsExactly(new Keyword("落日飛車 演唱會", 3));
    }

    @Test
    void keepsOnlyTheFirstTenTerms() {
        assertThat(parser.parse("a b c d e f g h i j").keywords()).hasSize(10);
        assertThat(parser.parse("a b c d e f g h i j k l").keywords())
                .extracting(Keyword::text).containsExactly("a", "b", "c", "d", "e", "f", "g", "h", "i", "j");
    }

    @Test
    void givesTermsOutsideTheWeightTableTheHighestWeight() {
        assertThat(parser.parse("落日飛車 演唱會 樂團").keywords()).containsExactly(
                new Keyword("演唱會", 3), new Keyword("落日飛車", 3), new Keyword("樂團", 1));
    }

    @Test
    void truncatesLongTermsByUnicodeCharacters() {
        String term = "𠮷".repeat(50);
        assertThat(parser.parse(term).keywords()).containsExactly(new Keyword(term, 3));
        assertThat(parser.parse(term + "𠮷𠮷").keywords()).containsExactly(new Keyword(term, 3));
    }

    @ParameterizedTest
    @ValueSource(strings = {"No Party For Cao Dong", "no party for cao dong"})
    void joinsTheFiveWordEnglishBandName(String name) {
        assertThat(parser.parse(name + " 演唱會").keywords()).containsExactly(
                new Keyword("演唱會", 3), new Keyword("草東沒有派對", 3));
    }

    @Test
    void joinsBandNamesThatHaveNoAlias() {
        assertThat(parser.parse("Tizzy Bac 演唱會").keywords()).containsExactly(
                new Keyword("tizzy bac", 3), new Keyword("演唱會", 3));
        // 不是團名的相鄰英文詞仍分開
        assertThat(parser.terms("tizzy rock")).containsExactly("tizzy", "rock");
    }

    @Test
    void everyMultiWordNameFitsInThePhraseLimit() {
        assertThat(KnownBands.load().keySet())
                .allMatch(name -> TextNormalizer.normalize(name).split(" ").length <= QueryParser.MAX_PHRASE_WORDS);
    }

    @Test
    void proposalRulesDoNotJoinBandNames() {
        assertThat(ScoringRules.PROPOSAL.queryParser().terms("Tizzy Bac")).containsExactly("tizzy", "bac");
    }
}
