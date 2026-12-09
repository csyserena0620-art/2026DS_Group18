package com.group18.band.crawler;

import com.group18.band.model.PageContent;
import org.junit.jupiter.api.Test;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 離線檢查 src/main/resources/fixtures 的展示快照：每筆索引都讀得到、內容是實際正文、連結都指向其他快照。負責人：C
 */
class FixtureSnapshotsTest {

    /** 精簡後的正文仍應遠多於一兩句摘要；目前最短的一頁約 800 字。 */
    private static final int MIN_BODY_CHARS = 500;

    private final FixtureFetcher fixtures = new FixtureFetcher("fixtures");
    private final HTMLHandler handler = new HTMLHandler(fixtures);

    private static Map<String, String> index() throws IOException {
        try (InputStream json = FixtureSnapshotsTest.class.getResourceAsStream("/fixtures/index.json")) {
            assertThat(json).as("fixtures/index.json").isNotNull();
            return JsonMapper.builder().build().readValue(json, new TypeReference<Map<String, String>>() {});
        }
    }

    @Test
    void everyIndexEntryUsesANormalizedUrlAndLoadsRealBodyText() throws Exception {
        Map<String, String> index = index();
        assertThat(index).hasSize(15);
        for (Map.Entry<String, String> entry : index.entrySet()) {
            String url = entry.getKey();
            assertThat(UrlNormalizer.normalize(url)).as("索引鍵需先正規化").isEqualTo(url);

            String html = fixtures.fetch(url);
            assertThat(html).as(entry.getValue())
                    .contains("<!-- 快照來源：")
                    .doesNotContain("<script", "<style", "rel=\"canonical\"");

            PageContent page = handler.parseTags(url, html);
            assertThat(page.title()).as(entry.getValue()).isNotBlank();
            assertThat(page.bodyText().length()).as(entry.getValue() + " 的正文字數").isGreaterThan(MIN_BODY_CHARS);
        }
    }

    @Test
    void everyLinkInASnapshotPointsToAnotherSnapshot() throws Exception {
        Map<String, String> index = index();
        for (String url : index.keySet()) {
            PageContent page = handler.parseTags(url, fixtures.fetch(url));
            assertThat(page.links()).as(url + " 的連結").allSatisfy(link -> {
                assertThat(index).containsKey(link);
                assertThat(link).isNotEqualTo(url);
            });
        }
    }

    @Test
    void representativeSnapshotsKeepTheirContentAndLinks() throws Exception {
        String megaport = "https://zh.wikipedia.org/zh-tw/%E5%A4%A7%E6%B8%AF%E9%96%8B%E5%94%B1";
        String fireEx = "https://zh.wikipedia.org/zh-tw/%E6%BB%85%E7%81%AB%E5%99%A8%E6%A8%82%E5%9C%98";
        PageContent festival = handler.parseTags(megaport, fixtures.fetch(megaport));
        assertThat(festival.bodyText()).contains("大港開唱", "高雄");
        assertThat(festival.links()).contains(fireEx);

        String sunset = "https://zh.wikipedia.org/zh-tw/%E8%90%BD%E6%97%A5%E9%A3%9B%E8%BB%8A";
        assertThat(handler.parseTags(sunset, fixtures.fetch(sunset)).bodyText()).contains("Sunset Rollercoaster", "樂團");

        String tixcraft = "https://tixcraft.com/activity";
        assertThat(handler.parseTags(tixcraft, fixtures.fetch(tixcraft)).bodyText()).contains("演唱會");
    }
}
