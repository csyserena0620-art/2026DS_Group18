package com.group18.band.query;

import com.group18.band.model.Keyword;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class QueryIntentTest {

    private final QueryParser parser = new QueryParser(WeightTable.defaults());

    private QueryIntent analyze(String query) {
        return QueryIntent.analyze(parser.parse(query).keywords(), WeightTable.defaults());
    }

    @ParameterizedTest
    @CsvSource({
            "落日飛車 演唱會, LIVE",
            "大港開唱 門票, LIVE",
            "告五人 代表作, SONG",
            "草東沒有派對 專輯, SONG",
            "大象體操 音樂類型, STYLE",
            "落日飛車, GENERAL",
            "滅火器 成員, GENERAL",
            "告五人 成名曲 演唱會, LIVE"})
    void detectsTheIntentFromIntentWordsAndTheirSynonyms(String query, SearchIntent expected) {
        assertThat(analyze(query).intent()).isEqualTo(expected);
    }

    @Test
    void entitiesAreTheWordsThatAreNeitherWeightedNorIntentWords() {
        QueryIntent intent = analyze("落日飛車 演唱會 售票 樂團 成員");

        assertThat(intent.entities()).extracting(Keyword::text).containsExactly("落日飛車");
        assertThat(intent.hasEntities()).isTrue();
    }

    @Test
    void aQueryOfIntentWordsOnlyHasNoEntity() {
        QueryIntent intent = analyze("演唱會 售票");

        assertThat(intent.hasEntities()).isFalse();
        assertThat(intent.intent()).isEqualTo(SearchIntent.LIVE);
    }

    @Test
    void searchTermsUseOnlyTheEntitiesWhenThereAreAny() {
        List<Keyword> keywords = parser.parse("茄子蛋 演唱會").keywords();

        assertThat(QueryIntent.analyze(keywords, WeightTable.defaults()).searchTerms(keywords))
                .containsExactly("茄子蛋");

        List<Keyword> noEntity = parser.parse("演唱會 售票").keywords();
        assertThat(QueryIntent.analyze(noEntity, WeightTable.defaults()).searchTerms(noEntity))
                .containsExactlyInAnyOrder("演唱會", "售票");
    }

    @Test
    void favoredHostsIncludeSubdomains() {
        assertThat(SearchIntent.LIVE.favors("vagabondfest.kktix.cc")).isTrue();
        assertThat(SearchIntent.LIVE.favors("tixcraft.com")).isTrue();
        assertThat(SearchIntent.LIVE.favors("notkktix.cc")).isFalse();
        assertThat(SearchIntent.SONG.favors("zh.wikipedia.org")).isTrue();
        assertThat(SearchIntent.STYLE.favors(null)).isFalse();
    }
}
