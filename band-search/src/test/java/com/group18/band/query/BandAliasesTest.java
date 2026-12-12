package com.group18.band.query;

import com.group18.band.model.Keyword;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class BandAliasesTest {

    @Test
    void parsesTabSeparatedGroupsAndSkipsCommentsBlankLinesAndSingleTerms() throws IOException {
        String tsv = "# 註解\n\n落日飛車\tSunset Rollercoaster\n只有一個詞\n 告五人 \t Accusefive \t\n";

        List<List<String>> groups = BandAliases.parse(new ByteArrayInputStream(tsv.getBytes(StandardCharsets.UTF_8)));

        assertThat(groups).containsExactly(
                List.of("落日飛車", "Sunset Rollercoaster"),
                List.of("告五人", "Accusefive"));
    }

    @Test
    void defaultDictionaryLoadsAndIsMergedIntoTheDefaultSynonyms() {
        assertThat(BandAliases.load()).isNotEmpty();

        SynonymTable synonyms = SynonymTable.defaults();
        assertThat(synonyms.canonical("sunset rollercoaster")).isEqualTo("落日飛車");
        assertThat(synonyms.canonical("草東")).isEqualTo("草東沒有派對");
        assertThat(synonyms.canonical("落日飞车")).isEqualTo("落日飛車");
    }

    @Test
    void anEnglishOrShortNameInTheQueryBecomesTheCanonicalBand() {
        List<Keyword> keywords = new QueryParser(WeightTable.defaults()).parse("\"Sunset Rollercoaster\" 草東").keywords();

        assertThat(keywords).extracting(Keyword::text).containsExactlyInAnyOrder("落日飛車", "草東沒有派對");
    }

    @Test
    void anUnquotedMultiWordNameIsJoinedIntoOneKeyword() {
        List<Keyword> keywords = new QueryParser(WeightTable.defaults())
                .parse("Sunset Rollercoaster 演唱會 Elephant Gym").keywords();

        assertThat(keywords).extracting(Keyword::text).containsExactlyInAnyOrder("落日飛車", "演唱會", "大象體操");
        // 不是已知詞組的英文詞照常分開
        assertThat(new QueryParser(WeightTable.defaults()).parse("sunset beach").keywords())
                .extracting(Keyword::text).containsExactlyInAnyOrder("sunset", "beach");
    }

    @Test
    void everyNameOfTheBandCountsButTheLongNameIsNotCountedTwice() {
        List<Keyword> keywords = new QueryParser(WeightTable.defaults()).parse("草東沒有派對").keywords();

        var detail = new Scorer().score("草東沒有派對（No Party For Cao Dong）簡稱草東", keywords);

        assertThat(detail.hits()).containsEntry("草東沒有派對", 3);
    }
}
