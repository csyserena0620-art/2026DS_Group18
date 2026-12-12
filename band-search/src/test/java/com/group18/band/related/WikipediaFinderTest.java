package com.group18.band.related;

import com.group18.band.model.CrawlResult;
import com.group18.band.model.CrawledPage;
import com.group18.band.model.PageContent;
import com.group18.band.rank.WebTree;
import com.group18.band.rank.WebTreeBuilder;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class WikipediaFinderTest {

    private static final String SEARCH_JSON = """
            {"query":{"searchinfo":{"totalhits":2},"search":[
              {"ns":0,"title":"寶可夢動畫音樂列表"},
              {"ns":0,"title":"寶可夢 旅途"},
              {"ns":0,"title":""}
            ]}}""";

    /** 記錄請求網址並回傳固定內容的假 HTTP。 */
    private static final class FakeHttp implements HttpTransport {
        final List<URI> gets = new ArrayList<>();
        final String body;
        final boolean fail;

        FakeHttp(String body, boolean fail) {
            this.body = body;
            this.fail = fail;
        }

        @Override
        public String get(URI uri) throws IOException {
            gets.add(uri);
            if (fail) {
                throw new IOException("HTTP 429");
            }
            return body;
        }

        @Override
        public String postJson(URI uri, String json, String bearerToken) {
            throw new AssertionError("維基百科只用 GET");
        }
    }

    private static CrawlResult crawled(String url, String title) {
        PageContent content = new PageContent(url, title, title + " 主題曲", List.of());
        return new CrawlResult(url, List.of(new CrawledPage(url, null, 0, content)), List.of());
    }

    @Test
    void parsesTitlesAndSkipsBlankOnes() {
        assertThat(WikipediaFinder.parseTitles(SEARCH_JSON)).containsExactly("寶可夢動畫音樂列表", "寶可夢 旅途");
        assertThat(WikipediaFinder.parseTitles("{}")).isEmpty();
    }

    @Test
    void parsesTheSpellingSuggestion() {
        assertThat(WikipediaFinder.parseSuggestion("""
                {"query":{"searchinfo":{"totalhits":0,"suggestion":"茄子蛋"},"search":[]}}"""))
                .hasValue("茄子蛋");
        assertThat(WikipediaFinder.parseSuggestion(SEARCH_JSON)).isEmpty();
        assertThat(WikipediaFinder.parseSuggestion("{}")).isEmpty();
    }

    @Test
    void suggestAsksTheSearchApiForASuggestionAndIgnoresFailures() {
        FakeHttp http = new FakeHttp("""
                {"query":{"searchinfo":{"suggestion":"茄子蛋"},"search":[]}}""", false);

        assertThat(WikipediaFinder.suggester(http).suggest("茄子旦")).hasValue("茄子蛋");
        assertThat(http.gets).singleElement().satisfies(uri -> assertThat(uri.toString())
                .contains("srinfo=suggestion").contains("srlimit=1"));
        assertThat(WikipediaFinder.suggester(new FakeHttp("", true)).suggest("茄子旦")).isEmpty();
        assertThat(WikipediaFinder.suggester(new FakeHttp("not json", false)).suggest("茄子旦")).isEmpty();
        assertThat(WikipediaFinder.suggester(http).suggest(" ")).isEmpty();
    }

    @Test
    void buildsTraditionalChinesePageUrls() {
        String url = WikipediaFinder.pageUrl("寶可夢 旅途");
        assertThat(url).startsWith("https://zh.wikipedia.org/zh-tw/").doesNotContain(" ", "+");
        assertThat(URLDecoder.decode(url.substring(url.lastIndexOf('/') + 1), StandardCharsets.UTF_8))
                .isEqualTo("寶可夢_旅途");
    }

    @Test
    void searchesQueryPlusMusicAndCrawlsEachResultPage() {
        FakeHttp http = new FakeHttp(SEARCH_JSON, false);
        String first = WikipediaFinder.pageUrl("寶可夢動畫音樂列表");
        String second = WikipediaFinder.pageUrl("寶可夢 旅途");
        List<List<String>> requested = new ArrayList<>();
        PageLoader loader = urls -> {
            requested.add(urls);
            // 第二頁讀不到：pages 為空，WebTreeBuilder 回傳 null，應被略過
            return List.of(crawled(first, "寶可夢動畫音樂列表"), new CrawlResult(second, List.of(), List.of(second)));
        };

        WikipediaFinder finder = new WikipediaFinder(http, loader, new WebTreeBuilder(), 5);
        List<WebTree> trees = finder.find(List.of("寶可夢"), Topic.MUSIC);

        assertThat(requested).containsExactly(List.of(first, second));
        assertThat(trees).extracting(t -> t.root().getTitle()).containsExactly("寶可夢動畫音樂列表");
        assertThat(http.gets).hasSize(1);
        String query = URLDecoder.decode(http.gets.get(0).getRawQuery(), StandardCharsets.UTF_8);
        assertThat(query).contains("list=search", "srlimit=5", "srsearch=寶可夢 音樂");

        finder.find(List.of("郁", "方"), Topic.ENTERTAINMENT);
        String entertainment = URLDecoder.decode(http.gets.get(1).getRawQuery(), StandardCharsets.UTF_8);
        assertThat(entertainment).contains("srsearch=郁 方 演員");
    }

    @Test
    void searchFailureReturnsEmptyWithoutCrawling() {
        PageLoader loader = urls -> {
            throw new AssertionError("搜尋失敗時不應讀取頁面");
        };

        List<WebTree> trees = new WikipediaFinder(new FakeHttp("", true), loader, new WebTreeBuilder(), 5)
                .find(List.of("寶可夢"), Topic.MUSIC);

        assertThat(trees).isEmpty();
    }

    @Test
    void malformedJsonReturnsEmpty() {
        PageLoader loader = urls -> List.of();
        assertThat(new WikipediaFinder(new FakeHttp("not json", false), loader, new WebTreeBuilder(), 5)
                .find(List.of("寶可夢"), Topic.MUSIC)).isEmpty();
    }

    @Test
    void pageLoaderErrorReturnsEmpty() {
        PageLoader loader = urls -> {
            throw new IllegalStateException("boom");
        };

        assertThat(new WikipediaFinder(new FakeHttp(SEARCH_JSON, false), loader, new WebTreeBuilder(), 5)
                .find(List.of("寶可夢"), Topic.MUSIC)).isEmpty();
    }
}
