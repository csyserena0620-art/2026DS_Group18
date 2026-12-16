package com.group18.band.crawler;

import com.group18.band.model.CrawlResult;
import com.group18.band.model.CrawledPage;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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

    @Test
    void sameSiteIsReadOnePageAtATimeWithTheDelayAndRootsComeFirst() throws Exception {
        long delayMs = 20;
        List<String> order = Collections.synchronizedList(new ArrayList<>());
        AtomicInteger reading = new AtomicInteger();
        AtomicLong lastEnd = new AtomicLong();
        AtomicBoolean broken = new AtomicBoolean();
        Crawler crawler = new Crawler(new HTMLHandler(url -> {
            long sinceLast = System.nanoTime() - lastEnd.get();
            if (reading.incrementAndGet() > 1
                    || (!order.isEmpty() && sinceLast < TimeUnit.MILLISECONDS.toNanos(delayMs))) {
                broken.set(true);
            }
            order.add(url);
            try {
                Thread.sleep(30);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            reading.decrementAndGet();
            lastEnd.set(System.nanoTime());
            return links("/child");
        }), new CrawlConfig(1, 2, delayMs, true));

        // 不同子網域（a.band.test、b.band.test）視為同一個網站
        List<Thread> threads = new ArrayList<>();
        for (String name : List.of("a", "b", "c")) {
            threads.add(Thread.startVirtualThread(() -> crawler.crawl("https://" + name + ".band.test/")));
        }
        for (Thread thread : threads) {
            thread.join();
        }

        assertFalse(broken.get(), "同一網站不能同時讀取，且要保持間隔");
        assertEquals(6, order.size());
        assertTrue(order.subList(0, 3).stream().noneMatch(url -> url.endsWith("/child")), order.toString());
    }

    @Test
    void stopsWhenTheSiteKeepsRefusing() {
        String[] refused = IntStream.range(0, 40).mapToObj(i -> "/detail/" + i).toArray(String[]::new);
        CrawlResult result = crawler(Map.of(ROOT, links(refused)), 1, 15).crawl(ROOT);

        assertEquals(List.of(ROOT), urls(result));
        assertEquals(Crawler.MAX_CONSECUTIVE_FAILURES, result.failedUrls().size());
        assertEquals(1 + Crawler.MAX_CONSECUTIVE_FAILURES, requests.size());
    }

    @Test
    void pageRedirectedToAnAlreadyReadPageIsNotCountedTwice() {
        String band = ROOT + "band";
        Crawler crawler = crawler(Map.of(
                band, canonical("/band", "樂團") + links("/alias", "/song", "/"),
                // /alias 重新導向到 /band：內容相同，正式網址是 /band
                ROOT + "alias", canonical("/band", "樂團（別名）"),
                // 每一頁的正式網址都寫成首頁的網站：標題不同就保留
                ROOT, canonical("/", "首頁"),
                ROOT + "song", canonical("/", "歌曲")), 1, 15);

        CrawlResult result = crawler.crawl(band);

        assertEquals(List.of(band, ROOT + "song", ROOT), urls(result));
        assertTrue(result.failedUrls().isEmpty());
    }

    private static String canonical(String href, String title) {
        return "<head><title>" + title + "</title><link rel=\"canonical\" href=\"" + href + "\"></head>";
    }

    @Test
    void readsVariantsOfTheSamePageOnlyOnce() {
        String wiki = "https://zh.wikipedia.org";
        String root = wiki + "/zh-tw/%E5%91%8A%E4%BA%94%E4%BA%BA";
        String song = wiki + "/wiki/%E6%AD%8C";
        Crawler crawler = crawler(Map.of(
                root, links("/wiki/%E5%91%8A%E4%BA%94%E4%BA%BA", "/zh-hk/%e5%91%8a%E4%BA%94%E4%BA%BA", song,
                        "/zh-tw/%E6%AD%8C", "/wiki/%E6%AD%8C?utm_source=x"),
                song, links()), 1, 15);

        assertEquals(List.of(root, song), urls(crawler.crawl(root)));
        assertEquals(List.of(root, song), requests);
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
