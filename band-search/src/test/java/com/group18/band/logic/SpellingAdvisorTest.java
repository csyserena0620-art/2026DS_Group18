package com.group18.band.logic;

import com.group18.band.query.QueryParser;
import com.group18.band.query.SpellingCorrector;
import com.group18.band.query.WeightTable;
import com.group18.band.related.HttpTransport;
import com.group18.band.related.SpellingSuggester;
import com.group18.band.related.WikipediaFinder;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** 拼字提示：先用自己的字典，給不出建議時才問維基百科（用假的 HttpTransport，不連網）。 */
class SpellingAdvisorTest {

    private static final QueryParser PARSER = new QueryParser(WeightTable.defaults());

    /** 回傳固定 JSON（或拋出例外）並記錄請求的假 HTTP。 */
    private static final class FakeWikipedia implements HttpTransport {
        final List<URI> gets = new ArrayList<>();
        final String body;

        FakeWikipedia(String body) {
            this.body = body;
        }

        @Override
        public String get(URI uri) throws IOException {
            gets.add(uri);
            if (body == null) {
                throw new IOException("connection refused");
            }
            return body;
        }

        @Override
        public String postJson(URI uri, String json, String bearerToken) {
            throw new AssertionError("維基百科只用 GET");
        }
    }

    private static String suggestion(String text) {
        return """
                {"batchcomplete":"","query":{"searchinfo":{"totalhits":0,"suggestion":"%s"},"search":[]}}"""
                .formatted(text);
    }

    private static SpellingAdvisor advisor(HttpTransport http) {
        return new SpellingAdvisor(PARSER, SpellingCorrector.defaults(), WikipediaFinder.suggester(http),
                WeightTable.defaults());
    }

    @Test
    void dictionaryCorrectionKeepsTheOrderTheUserTyped() {
        FakeWikipedia wiki = new FakeWikipedia(suggestion("不該用到"));

        assertThat(advisor(wiki).suggest("落日非車 演唱會")).hasValue("落日飛車 演唱會");
        assertThat(advisor(wiki).suggest("演唱會 Sunset Rollercoster")).hasValue("演唱會 落日飛車");
        // 字典已經修正：不呼叫維基百科
        assertThat(wiki.gets).isEmpty();
    }

    @Test
    void wikipediaSuggestionIsUsedWhenTheDictionaryHasNone() {
        FakeWikipedia wiki = new FakeWikipedia(suggestion("陳小明 演唱會"));

        assertThat(advisor(wiki).suggest("陳小名 演唱會")).hasValue("陳小明 演唱會");
        assertThat(wiki.gets).hasSize(1);
        String url = URLDecoder.decode(wiki.gets.get(0).toString(), StandardCharsets.UTF_8);
        assertThat(url).contains("srinfo=suggestion").contains("srsearch=陳小名 演唱會");
    }

    @Test
    void noWikipediaSuggestionMeansNoSuggestion() {
        FakeWikipedia wiki = new FakeWikipedia("""
                {"query":{"searchinfo":{"totalhits":3},"search":[{"title":"陳小明"}]}}""");

        assertThat(advisor(wiki).suggest("陳小名 演唱會")).isEmpty();
        assertThat(wiki.gets).hasSize(1);
    }

    @Test
    void wikipediaSuggestionTooFarFromTheQueryIsIgnored() {
        assertThat(advisor(new FakeWikipedia(suggestion("寶可夢 動畫 主題曲"))).suggest("陳小名 演唱會")).isEmpty();
        // 和原查詢正規化後相同也不採用
        assertThat(advisor(new FakeWikipedia(suggestion("陳小名  演唱會"))).suggest("陳小名 演唱會")).isEmpty();
    }

    @Test
    void connectionFailureIsIgnoredSilently() {
        FakeWikipedia wiki = new FakeWikipedia(null);

        assertThat(advisor(wiki).suggest("陳小名 演唱會")).isEmpty();
        assertThat(wiki.gets).hasSize(1);
    }

    @Test
    void wikipediaIsNotAskedWithoutAnUnknownEntity() {
        FakeWikipedia wiki = new FakeWikipedia(suggestion("任何建議"));

        // 只有通用詞、或實體已在字典裡（含別名）
        assertThat(advisor(wiki).suggest("演唱會 售票")).isEmpty();
        assertThat(advisor(wiki).suggest("落日飛車 演唱會")).isEmpty();
        assertThat(advisor(wiki).suggest("Sunset Rollercoaster")).isEmpty();
        assertThat(wiki.gets).isEmpty();
    }

    @Test
    void disabledSuggesterNeverSuggests() {
        SpellingAdvisor advisor = new SpellingAdvisor(PARSER, SpellingCorrector.defaults(), SpellingSuggester.NONE,
                WeightTable.defaults());

        assertThat(advisor.suggest("陳小名 演唱會")).isEmpty();
        assertThat(advisor.suggest("茄子旦")).hasValue("茄子蛋");
    }

    @Test
    void closeCorrectionRule() {
        assertThat(SpellingAdvisor.isCloseCorrection("茄子旦", "茄子蛋")).isTrue();
        assertThat(SpellingAdvisor.isCloseCorrection("茄子旦", "茄子旦")).isFalse();
        assertThat(SpellingAdvisor.isCloseCorrection("茄子旦", "番茄炒蛋")).isFalse();
        assertThat(SpellingAdvisor.isCloseCorrection("蛋", "旦")).isFalse();
    }

    @Test
    void knownEntertainersAreNeverCorrected() {
        SpellingAdvisor advisor = new SpellingAdvisor(PARSER, SpellingCorrector.defaults(),
                query -> java.util.Optional.of("郁安"), WeightTable.defaults());

        assertThat(advisor.advise("郁方")).isEmpty();
        assertThat(advisor.advise("郁芳")).isEmpty();
    }
}
