package com.group18.band.related;

import com.group18.band.rank.WebTree;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URI;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TavilyFinderTest {

    private static final String RESPONSE = """
            {"results":[
              {"url":"https://a.test/theme","title":"寶可夢主題曲","content":"動畫主題曲由松本梨香演唱"},
              {"url":"","title":"沒有網址","content":"略過"},
              {"url":"https://b.test/","content":"沒有標題"}
            ]}""";

    @Test
    void parsesResultsIntoSingleNodeTrees() {
        List<WebTree> trees = TavilyFinder.parseResults(RESPONSE);

        assertThat(trees).extracting(t -> t.root().getUrl()).containsExactly("https://a.test/theme", "https://b.test/");
        assertThat(trees.get(0).root().getTitle()).isEqualTo("寶可夢主題曲");
        assertThat(trees.get(0).root().getBodyText()).contains("寶可夢主題曲", "松本梨香");
        // 沒有標題時以網址當標題
        assertThat(trees.get(1).root().getTitle()).isEqualTo("https://b.test/");
    }

    @Test
    void postsQueryPlusMusicWordsWithBearerKey() {
        String[] sent = new String[3];
        HttpTransport http = new HttpTransport() {
            @Override
            public String get(URI uri) {
                throw new AssertionError("Tavily 只用 POST");
            }

            @Override
            public String postJson(URI uri, String json, String bearerToken) {
                sent[0] = uri.toString();
                sent[1] = json;
                sent[2] = bearerToken;
                return RESPONSE;
            }
        };

        List<WebTree> trees = new TavilyFinder(http, "secret-key", 5).find(List.of("寶可夢"), Topic.MUSIC);

        assertThat(trees).hasSize(2);
        assertThat(sent[0]).isEqualTo("https://api.tavily.com/search");
        assertThat(sent[1]).contains("\"query\":\"寶可夢 音樂 歌曲\"", "\"max_results\":5");
        assertThat(sent[2]).isEqualTo("secret-key");

        new TavilyFinder(http, "secret-key", 5).find(List.of("郁方"), Topic.ENTERTAINMENT);
        assertThat(sent[1]).contains("\"query\":\"郁方 藝人 演員 演藝\"");
    }

    @Test
    void httpFailureReturnsEmpty() {
        HttpTransport failing = new HttpTransport() {
            @Override
            public String get(URI uri) {
                throw new AssertionError();
            }

            @Override
            public String postJson(URI uri, String json, String bearerToken) throws IOException {
                throw new IOException("HTTP 401");
            }
        };

        assertThat(new TavilyFinder(failing, "bad", 5).find(List.of("寶可夢"), Topic.MUSIC)).isEmpty();
    }
}
