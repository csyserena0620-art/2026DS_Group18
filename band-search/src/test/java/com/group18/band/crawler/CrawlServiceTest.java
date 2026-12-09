package com.group18.band.crawler;

import com.group18.band.model.CrawlResult;
import org.junit.jupiter.api.Test;

import java.time.Duration;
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

    private static Crawler crawler(HtmlFetcher fetcher) {
        return new Crawler(new HTMLHandler(fetcher), new CrawlConfig(0, 1, 0, true));
    }
}
