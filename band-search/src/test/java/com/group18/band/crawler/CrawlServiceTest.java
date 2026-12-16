package com.group18.band.crawler;

import com.group18.band.model.CrawlResult;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CrawlServiceTest {

    private static final String ROOT = "https://music.test/";

    @Test
    void cachesNormalizedRootAndExpiresFromCompletionTime() {
        AtomicInteger fetches = new AtomicInteger();
        AtomicLong time = new AtomicLong();
        Crawler crawler = crawler(url -> {
            fetches.incrementAndGet();
            time.addAndGet(10);
            return "<p>音樂</p>";
        });
        CrawlService service = new CrawlService(crawler, Duration.ofNanos(5), time::get);

        CrawlResult first = service.getOrCrawl("HTTPS://MUSIC.test:443/#top");
        time.set(14);
        assertSame(first, service.getOrCrawl(ROOT));
        assertEquals(1, fetches.get());

        time.set(15);
        assertNotSame(first, service.getOrCrawl(ROOT));
        assertEquals(2, fetches.get());
    }

    @Test
    void clearRemovesCachedResults() {
        AtomicInteger fetches = new AtomicInteger();
        CrawlService service = new CrawlService(crawler(url -> {
            fetches.incrementAndGet();
            return "<p>音樂</p>";
        }), Duration.ofMinutes(1));

        CrawlResult first = service.getOrCrawl(ROOT);
        service.clear();
        assertNotSame(first, service.getOrCrawl(ROOT));
        assertEquals(2, fetches.get());
    }

    @Test
    void concurrentRequestsShareTheSameFetch() throws Exception {
        AtomicInteger fetches = new AtomicInteger();
        CountDownLatch fetching = new CountDownLatch(1);
        CountDownLatch secondRequest = new CountDownLatch(1);
        CountDownLatch finishFetch = new CountDownLatch(1);
        CrawlService service = new CrawlService(crawler(url -> {
            fetches.incrementAndGet();
            fetching.countDown();
            try {
                if (!finishFetch.await(5, TimeUnit.SECONDS)) {
                    throw new FetchException("等待測試放行逾時");
                }
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new FetchException("測試執行中斷", exception);
            }
            return "<p>音樂</p>";
        }), Duration.ofMinutes(1));

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            try {
                Future<CrawlResult> first = executor.submit(() -> service.getOrCrawl(ROOT));
                assertTrue(fetching.await(5, TimeUnit.SECONDS));
                Future<CrawlResult> second = executor.submit(() -> {
                    secondRequest.countDown();
                    return service.getOrCrawl(ROOT);
                });
                assertTrue(secondRequest.await(5, TimeUnit.SECONDS));

                finishFetch.countDown();
                assertSame(first.get(5, TimeUnit.SECONDS), second.get(5, TimeUnit.SECONDS));
                assertEquals(1, fetches.get());
            } finally {
                finishFetch.countDown();
            }
        }
    }

    @Test
    void crawlsDifferentSitesAtTheSameTimeAndKeepsTheOrder() {
        CountDownLatch bothStarted = new CountDownLatch(2);
        CrawlService service = new CrawlService(crawler(url -> {
            bothStarted.countDown();
            waitFor(bothStarted);
            return "<p>音樂</p>";
        }), Duration.ofMinutes(1));

        List<CrawlResult> results = service.getOrCrawlAll(List.of("https://b.test/", "https://a.test/"));

        assertEquals(List.of("https://b.test/", "https://a.test/"),
                results.stream().map(CrawlResult::rootUrl).toList());
        assertTrue(results.stream().allMatch(result -> result.pages().size() == 1));
    }

    @Test
    void returnsPagesReadSoFarAtTheTimeLimitAndFinishesInTheBackground() {
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger fetches = new AtomicInteger();
        Crawler crawler = new Crawler(new HTMLHandler(url -> {
            fetches.incrementAndGet();
            if (url.equals(ROOT)) {
                return "<a href='/slow'>活動</a>";
            }
            waitFor(release);
            return "<p>音樂</p>";
        }), new CrawlConfig(1, 5, 0, true));
        CrawlService service = new CrawlService(crawler, Duration.ofMinutes(1), Duration.ofMillis(400));

        // 快的種子有主頁沒子頁；主頁也讀不到的種子回傳沒有頁面的結果
        List<CrawlResult> partial = service.getOrCrawlAll(List.of(ROOT, "https://stuck.test/"));
        assertEquals(1, partial.get(0).pages().size());
        assertTrue(partial.get(1).pages().isEmpty());
        assertEquals(List.of("https://stuck.test/"), partial.get(1).failedUrls());

        release.countDown();
        assertEquals(2, service.getOrCrawl(ROOT).pages().size());
        assertEquals(1, service.getOrCrawl("https://stuck.test/").pages().size());
        assertEquals(3, fetches.get(), "背景工作要共用，不能重抓");
    }

    @Test
    void recentlyExpiredResultIsUsedWhileRefreshingInTheBackground() {
        AtomicLong time = new AtomicLong();
        AtomicInteger fetches = new AtomicInteger();
        CountDownLatch release = new CountDownLatch(1);
        CrawlService service = new CrawlService(crawler(url -> {
            if (fetches.incrementAndGet() > 1) {
                waitFor(release);
            }
            return "<p>音樂</p>";
        }), Duration.ofNanos(10), Duration.ofSeconds(5), time::get);

        CrawlResult first = service.getOrCrawlAll(List.of(ROOT)).getFirst();
        time.set(15);
        assertSame(first, service.getOrCrawlAll(List.of(ROOT)).getFirst());

        release.countDown();
        CrawlResult refreshed = service.getOrCrawl(ROOT);
        assertNotSame(first, refreshed);
        assertSame(refreshed, service.getOrCrawlAll(List.of(ROOT)).getFirst());
        assertEquals(2, fetches.get());
    }

    @Test
    void failedSeedIsRetriedBeforeTheNormalCacheTimeIsOver() {
        AtomicLong time = new AtomicLong();
        AtomicInteger fetches = new AtomicInteger();
        CrawlService service = new CrawlService(crawler(url -> {
            if (fetches.incrementAndGet() == 1) {
                throw new FetchException("暫時讀不到");
            }
            return "<p>音樂</p>";
        }), Duration.ofMinutes(30), time::get);

        assertTrue(service.getOrCrawl(ROOT).pages().isEmpty());
        assertTrue(service.getOrCrawl(ROOT).pages().isEmpty());
        assertEquals(1, fetches.get());

        time.set(CrawlService.FAILURE_TTL.toNanos());
        assertEquals(1, service.getOrCrawl(ROOT).pages().size());
    }

    @Test
    void unexpectedErrorOfOneSeedDoesNotAffectTheOthers() {
        CrawlService service = new CrawlService(crawler(url -> {
            if (url.contains("broken")) {
                throw new IllegalStateException("boom");
            }
            return "<p>音樂</p>";
        }), Duration.ofMinutes(1));

        List<CrawlResult> results = service.getOrCrawlAll(List.of("https://broken.test/", ROOT));

        assertEquals(List.of("https://broken.test/"), results.get(0).failedUrls());
        assertEquals(1, results.get(1).pages().size());
        assertThrows(IllegalStateException.class, () -> service.getOrCrawl("https://broken.test/"));
    }

    private static void waitFor(CountDownLatch latch) throws FetchException {
        try {
            if (!latch.await(5, TimeUnit.SECONDS)) {
                throw new FetchException("等待測試放行逾時");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new FetchException("測試執行中斷", exception);
        }
    }

    private static Crawler crawler(HtmlFetcher fetcher) {
        return new Crawler(new HTMLHandler(fetcher), new CrawlConfig(0, 1, 0, true));
    }
}
