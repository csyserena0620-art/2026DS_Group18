package com.group18.band.related;

import com.group18.band.model.CrawlResult;
import com.group18.band.model.CrawledPage;
import com.group18.band.model.PageContent;
import com.group18.band.rank.WebTree;
import com.group18.band.rank.WebTreeBuilder;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URI;
import java.time.Duration;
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
    void queryAddsIntentWordsWithoutRepeatingTheUsersWords() {
        assertThat(TavilyFinder.query(List.of("茄子蛋"), Topic.LIVE)).isEqualTo("茄子蛋 演唱會 售票 演出");
        assertThat(TavilyFinder.query(List.of("茄子蛋", "演唱會"), Topic.LIVE)).isEqualTo("茄子蛋 演唱會 售票 演出");
        assertThat(TavilyFinder.query(List.of("告五人"), Topic.SONG)).isEqualTo("告五人 歌曲 代表作 專輯");
    }

    private static final String RAW_RESPONSE = """
            {"results":[
              {"url":"https://a.test/","title":"A","content":"摘要","raw_content":"完整內文"},
              {"url":"https://b.test/","title":"B","content":"只有摘要","raw_content":null},
              {"url":"https://c.test/","title":"C","content":"C 摘要"}
            ]}""";

    private static HttpTransport answering(String json, String[] sent) {
        return new HttpTransport() {
            @Override
            public String get(URI uri) {
                throw new AssertionError("Tavily 只用 POST");
            }

            @Override
            public String postJson(URI uri, String body, String bearerToken) {
                sent[0] = body;
                return json;
            }
        };
    }

    private static CrawlResult crawled(String url, String body, String... children) {
        List<CrawledPage> pages = new java.util.ArrayList<>();
        pages.add(new CrawledPage(url, null, 0, new PageContent(url, "爬到的 " + url, body, List.of())));
        for (String child : children) {
            pages.add(new CrawledPage(child, url, 1, new PageContent(child, child, "子頁 " + child, List.of())));
        }
        return new CrawlResult(url, pages, List.of());
    }

    @Test
    void prefersTheFullRawContentOverTheSnippet() {
        List<TavilyFinder.Hit> hits = TavilyFinder.parseHits(RAW_RESPONSE);

        assertThat(hits).extracting(TavilyFinder.Hit::text).containsExactly("完整內文", "只有摘要", "C 摘要");
    }

    @Test
    void crawlsEveryResultWithChildPagesAndKeepsTheSearchEngineOrder() {
        String[] sent = new String[1];
        String longBody = "落日飛車 ".repeat(60);
        PageLoader loader = urls -> List.of(
                crawled("https://a.test/", longBody, "https://a.test/child1", "https://a.test/child2"),
                new CrawlResult("https://b.test/", List.of(), List.of("https://b.test/")),
                crawled("https://c.test/", "太短"));

        List<WebTree> trees = new TavilyFinder(answering(RAW_RESPONSE, sent), "key", 15, loader, new WebTreeBuilder(),
                3, Duration.ZERO).find(List.of("落日飛車"), Topic.LIVE);

        assertThat(sent[0]).contains("\"include_raw_content\":true", "\"max_results\":15");
        assertThat(trees).extracting(t -> t.root().getUrl())
                .containsExactly("https://a.test/", "https://b.test/", "https://c.test/");
        // 爬到的頁面：用自己爬的正文與子頁建樹
        assertThat(trees.get(0).size()).isEqualTo(3);
        assertThat(trees.get(0).root().getTitle()).isEqualTo("爬到的 https://a.test/");
        assertThat(trees.get(0).root().getBodyText()).isEqualTo(longBody);
        // 沒爬到：只有根節點，用 Tavily 的內文
        assertThat(trees.get(1).size()).isEqualTo(1);
        assertThat(trees.get(1).root().getBodyText()).contains("只有摘要");
        // 爬到的正文太短（多半是 JavaScript 產生的網頁）：根頁改用 Tavily 的內文
        assertThat(trees.get(2).root().getBodyText()).isEqualTo("C 摘要");
    }

    @Test
    void failingLoaderFallsBackToTheSearchEngineText() {
        PageLoader failing = urls -> {
            throw new IllegalStateException("offline");
        };

        List<WebTree> trees = new TavilyFinder(answering(RAW_RESPONSE, new String[1]), "key", 15, failing,
                new WebTreeBuilder(), 3, Duration.ZERO).find(List.of("x"), Topic.MUSIC);

        assertThat(trees).hasSize(3).allSatisfy(t -> assertThat(t.size()).isEqualTo(1));
        assertThat(trees.get(0).root().getBodyText()).contains("完整內文");
    }

    @Test
    void onlyTheTopResultsAreCrawledAndTheRestUseTavilysTextWithoutAnyRequest() {
        List<List<String>> requested = new java.util.ArrayList<>();
        PageLoader loader = urls -> {
            requested.add(urls);
            return List.of(crawled("https://a.test/", "落日飛車 ".repeat(60), "https://a.test/child"));
        };

        List<WebTree> trees = new TavilyFinder(answering(RAW_RESPONSE, new String[1]), "key", 15, loader,
                new WebTreeBuilder(), 1, Duration.ZERO).find(List.of("落日飛車"), Topic.MUSIC);

        assertThat(requested).containsExactly(List.of("https://a.test/"));
        assertThat(trees).extracting(t -> t.root().getUrl())
                .containsExactly("https://a.test/", "https://b.test/", "https://c.test/");
        assertThat(trees.get(0).size()).isEqualTo(2);
        assertThat(trees.get(1).size()).isEqualTo(1);
        assertThat(trees.get(2).root().getBodyText()).contains("C 摘要");
    }

    @Test
    void theSameQueryIsSentToTavilyOnlyOnceWithinTheCacheTime() {
        int[] calls = {0};
        HttpTransport http = new HttpTransport() {
            @Override
            public String get(URI uri) {
                throw new AssertionError();
            }

            @Override
            public String postJson(URI uri, String json, String bearerToken) {
                calls[0]++;
                return RAW_RESPONSE;
            }
        };
        long[] now = {0};
        TavilyFinder finder = new TavilyFinder(http, "key", 15, null, null, 0, Duration.ofMinutes(30), () -> now[0]);

        List<WebTree> first = finder.find(List.of("落日飛車"), Topic.LIVE);
        List<WebTree> second = finder.find(List.of("落日飛車"), Topic.LIVE);
        finder.find(List.of("告五人"), Topic.LIVE);

        assertThat(calls[0]).isEqualTo(2);
        // 每次都建新的樹，計分時不會互相影響
        assertThat(second.get(0)).isNotSameAs(first.get(0));

        now[0] += Duration.ofMinutes(31).toNanos();
        finder.find(List.of("落日飛車"), Topic.LIVE);
        assertThat(calls[0]).isEqualTo(3);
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
