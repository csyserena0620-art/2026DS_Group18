package com.group18.band.query;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class QuerySegmenterTest {

    private final QuerySegmenter segmenter = QuerySegmenter.defaults();
    private final QueryParser parser = new QueryParser(WeightTable.defaults());

    /** 評估查詢集裡有空格的查詢，不打空格也要得到相同的關鍵字。 */
    @ParameterizedTest
    @ValueSource(strings = {"落日飛車 演唱會", "落日飛車 成名曲", "草東沒有派對 演唱會", "草東沒有派對 曲風", "滅火器 演唱會",
            "告五人 演唱會", "告五人 成名曲", "大象體操 曲風", "大港開唱 售票", "Legacy 演唱會", "Zepp 演唱會", "茄子蛋 演唱會",
            "告五人 演唱會 台灣", "周杰倫 演唱會"})
    void queriesWithoutSpacesGiveTheSameKeywords(String query) {
        assertThat(parser.parse(query.replace(" ", "")).keywords()).isEqualTo(parser.parse(query).keywords());
    }

    @ParameterizedTest
    @CsvSource({
            "告五人的歌, 告五人|歌",
            "草東巡演, 草東|巡演",
            "落日飛車告五人, 落日飛車|告五人",
            "演唱會落日飛車, 演唱會|落日飛車",
            "落日非車演唱會, 落日非車|演唱會",
            "新五月天演唱會, 新五月天|演唱會",
            "某某團的演唱會售票, 某某團|演唱會|售票"})
    void splitsKnownTermsAndClearSuffixes(String term, String expected) {
        assertThat(segmenter.split(term)).containsExactly(expected.split("\\|"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"落日飛車", "草東沒有派對", "巡迴演唱會", "滅火器樂團", "獨立音樂", "搖滾樂團", "流行音樂", "音樂祭",
            "傷心欲絕", "小演唱會", "maydays", "寶可夢", "五月天氣"})
    void keepsKnownTermsAndUnclearWordsWhole(String term) {
        assertThat(segmenter.split(term)).containsExactly(term);
    }

    @Test
    void quotedTermsAreNeverSplit() {
        assertThat(parser.terms("\"落日飛車演唱會\" 告五人演唱會"))
                .containsExactly("落日飛車演唱會", "告五人", "演唱會");
    }

    @Test
    void trieFindsTheLongestTermAndRespectsEnglishWordBoundaries() {
        TermTrie trie = new TermTrie();
        List.of("草東", "草東沒有派對", "mayday").forEach(trie::add);

        assertThat(trie.longestMatch("草東沒有派對演唱會", 0)).isEqualTo(6);
        assertThat(trie.longestMatch("草東沒有", 0)).isEqualTo(2);
        assertThat(trie.longestMatch("看草東", 1)).isEqualTo(3);
        assertThat(trie.longestMatch("maydays", 0)).isEqualTo(-1);
        assertThat(trie.contains("草東沒")).isFalse();
        assertThat(trie.contains("")).isFalse();
    }
}
