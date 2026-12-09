package com.group18.band.crawler;

import com.group18.band.model.PageContent;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class HTMLHandlerTest {

    private static final String URL = "https://music.test/page";
    private final HTMLHandler handler = new HTMLHandler(url -> {
        throw new FetchException("測試網址未設定：" + url);
    });

    @Test
    void extractsBodyTitleAndDistinctAbsoluteLinksInDocumentOrder() throws IOException {
        PageContent page;
        try (InputStream html = getClass().getResourceAsStream("/html/band-page.html")) {
            page = handler.parseTags("https://MUSIC.test:443/page/#top",
                    new String(html.readAllBytes(), StandardCharsets.UTF_8));
        }

        assertEquals(URL, page.url());
        assertEquals("樂團活動", page.title());
        assertEquals("今夜 有 樂團 現場 每週演出 節目 場次 導覽 來賓 信箱 按鈕", page.bodyText());
        assertEquals(List.of("https://music.test/shows/today", "https://music.test/media/guide.PDF?download=1",
                "https://other.test/guests"), page.links());
    }

    @Test
    void traversesDeeplyNestedDomWithoutRecursion() {
        String html = "<div>".repeat(3000) + "深層文字" + "</div>".repeat(3000);
        assertEquals("深層文字", handler.parseTags(URL, html).bodyText());
    }

    @Test
    void filtersNullAndBinaryLinksAndCanLimitToRootHost() {
        String event = "https://music.test/shows/today";
        String guest = "https://other.test/guests";
        PageContent page = new PageContent(URL, "", "", Arrays.asList(
                event, null, "https://music.test/press.pdf?download=1", "https://music.test/team.JPG",
                "https://music.test/team.jpeg", "https://music.test/team.png", "https://music.test/team.gif",
                "https://music.test/archive.zip", "https://music.test/live.mp3",
                "https://music.test/live.mp4#player", guest));

        assertEquals(List.of(event), handler.getSubLinks(page, "MUSIC.test", true));
        assertEquals(List.of(event, guest), handler.getSubLinks(page, null, false));
    }

    @Test
    void delegatesFetchingAndPreservesFetchException() throws FetchException {
        String html = "<p>現場</p>";
        assertEquals(html, new HTMLHandler(url -> {
            assertEquals(URL, url);
            return html;
        }).getHTML(URL));

        FetchException failure = new FetchException("讀取失敗");
        HTMLHandler failingHandler = new HTMLHandler(url -> { throw failure; });
        assertSame(failure, assertThrows(FetchException.class, () -> failingHandler.getHTML(URL)));
    }
}
