package com.group18.band.crawler;

import com.group18.band.model.CrawlResult;
import com.group18.band.model.CrawledPage;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CrawlerTest {

    private static final String ROOT = "https://music.test/";
    private static final String A = ROOT + "a";
    private static final String B = ROOT + "b";
    private static final String C = ROOT + "c";
    private static final String FOREIGN = "https://other.test/guest";

    private final List<String> requests = new ArrayList<>();

    @Test
    void skipsCyclesAndUsesFirstParentForSharedLinksInBfsOrder() {
        Crawler crawler = crawler(Map.of(
                ROOT, links("/a", "/b"),
                A, links("/", "/c/"),
                B, links("https://MUSIC.test:443/c#top"),
                C, links("/a")), 5, 20);

        CrawlResult result = crawler.crawl("HTTPS://MUSIC.test:443/#top");
        assertEquals(ROOT, result.rootUrl());
        assertEquals(List.of(ROOT, A, B, C), urls(result));
        assertEquals(urls(result), requests);
        assertEquals(List.of(0, 1, 1, 2), result.pages().stream().map(CrawledPage::depth).toList());
        assertNull(result.pages().getFirst().parentUrl());
        assertEquals(ROOT, result.pages().get(1).parentUrl());
        assertEquals(A, result.pages().get(3).parentUrl());
        assertTrue(result.failedUrls().isEmpty());
    }

    @Test
    void fetchesButDoesNotExpandPagesAtMaxDepth() {
        Crawler crawler = crawler(Map.of(ROOT, links("/a"), A, links("/b"), B, links()), 1, 20);
        assertEquals(List.of(ROOT, A), urls(crawler.crawl(ROOT)));
        assertEquals(List.of(ROOT, A), requests);
    }

    @Test
    void excludesDifferentHostAndBinaryPages() {
        Crawler crawler = crawler(Map.of(
                ROOT, links(FOREIGN, "/a", "/guide.PDF?download=1"), A, links(), FOREIGN, links()), 3, 20);
        assertEquals(List.of(ROOT, A), urls(crawler.crawl(ROOT)));
        assertEquals(List.of(ROOT, A), requests);
    }

    @Test
    void stopsAfterSuccessfulPageLimitAndKeepsFailedUrls() {
        Crawler crawler = crawler(Map.of(ROOT, links("/a", "/b", "/c"), B, links(), C, links()), 3, 2);
        CrawlResult result = crawler.crawl(ROOT);
        assertEquals(List.of(ROOT, B), urls(result));
        assertEquals(List.of(A), result.failedUrls());
        assertEquals(List.of(ROOT, A, B), requests);
    }

    @Test
    void rootFailureLeavesNoPages() {
        CrawlResult result = crawler(Map.of(), 3, 20).crawl(ROOT);
        assertTrue(result.pages().isEmpty());
        assertEquals(List.of(ROOT), result.failedUrls());
    }

    @Test
    void continuesAfterChildFailure() {
        CrawlResult result = crawler(Map.of(ROOT, links("/a", "/b"), B, links("/c"), C, links()), 3, 20).crawl(ROOT);
        assertEquals(List.of(ROOT, B, C), urls(result));
        assertEquals(List.of(A), result.failedUrls());
        assertEquals(B, result.pages().getLast().parentUrl());
    }

    @Test
    void waitsBetweenFetches() {
        long delayMs = 15;
        List<Long> times = new ArrayList<>();
        Crawler crawler = new Crawler(new HTMLHandler(url -> {
            times.add(System.nanoTime());
            return ROOT.equals(url) ? links("/a") : links();
        }), new CrawlConfig(1, 2, delayMs, true));

        assertEquals(List.of(ROOT, A), urls(crawler.crawl(ROOT)));
        assertTrue(times.get(1) - times.get(0) >= TimeUnit.MILLISECONDS.toNanos(delayMs));
    }

    private Crawler crawler(Map<String, String> html, int maxDepth, int maxPages) {
        return new Crawler(new HTMLHandler(url -> {
            requests.add(url);
            if (!html.containsKey(url)) {
                throw new FetchException("找不到測試頁面");
            }
            return html.get(url);
        }), new CrawlConfig(maxDepth, maxPages, 0, true));
    }

    private static List<String> urls(CrawlResult result) {
        return result.pages().stream().map(CrawledPage::url).toList();
    }

    private static String links(String... hrefs) {
        StringBuilder html = new StringBuilder("<p>樂團活動</p>");
        for (String href : hrefs) {
            html.append("<a href=\"").append(href).append("\">活動</a>");
        }
        return html.toString();
    }
}
