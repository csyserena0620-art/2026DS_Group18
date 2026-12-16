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
    void contentLinksComeBeforeMenusFootersAndPagination() {
        PageContent page = handler.parseTags(URL, """
                <nav><a href='/menu'>選單</a><a href='/news/1'>同一篇</a></nav>
                <main><a href='/list?page=2'>下一頁</a><a href='/news/1'>新聞</a><a href='/news/2'>新聞</a></main>
                <footer><a href='/contact'>聯絡</a></footer>""");

        assertEquals(List.of("https://music.test/news/1", "https://music.test/news/2", "https://music.test/menu",
                        "https://music.test/contact", "https://music.test/list?page=2"),
                handler.getSubLinks(page, "music.test", true));
    }

    @Test
    void skipsFunctionPagesButKeepsSimilarLookingContent() {
        String wiki = "https://zh.wikipedia.org";
        String article = wiki + "/wiki/%E5%91%8A%E4%BA%94%E4%BA%BA";
        String colonTitle = wiki + "/wiki/Re:%E5%BE%9E%E9%9B%B6";
        String terms = "https://music.test/news/terms-of-love";
        PageContent page = new PageContent(URL, "", "", List.of(
                "https://music.test/users/sign_in?next=/", "https://music.test/login/google",
                "https://music.test/privacy", "https://music.test/shows?locale=en",
                wiki + "/wiki/Special:SpecialPages", wiki + "/w/index.php?title=X&action=edit",
                wiki + "/wiki/Wikipedia:%E9%A6%96%E9%A1%B5", wiki + "/zh-tw/Category:%E6%A8%82%E5%9C%98",
                wiki + "/wiki/User_talk:X", article, colonTitle, terms));

        assertEquals(List.of(article, colonTitle, terms), handler.getSubLinks(page, null, false));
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
