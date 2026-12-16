package com.group18.band.related;

import com.group18.band.crawler.CrawlConfig;
import com.group18.band.crawler.Crawler;
import com.group18.band.crawler.FetchException;
import com.group18.band.crawler.HTMLHandler;
import com.group18.band.model.CrawlResult;
import com.group18.band.model.CrawledPage;
import com.group18.band.model.PageContent;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ParallelPageLoaderTest {

    private static CrawlResult ok(String url) {
        return new CrawlResult(url, List.of(new CrawledPage(url, null, 0, new PageContent(url, url, "x", List.of()))),
                List.of());
    }

    private static CrawlResult failed(String url) {
        return new CrawlResult(url, List.of(), List.of(url));
    }

    @Test
    void keepsInputOrderAndCachesOnlySuccessfulPagesUntilTtl() {
        AtomicInteger calls = new AtomicInteger();
        AtomicLong now = new AtomicLong();
        Crawler crawler = mock(Crawler.class);
        when(crawler.crawl(anyString())).thenAnswer(inv -> {
            calls.incrementAndGet();
            String url = inv.getArgument(0);
            return url.contains("bad") ? failed(url) : ok(url);
        });
        ParallelPageLoader loader = new ParallelPageLoader(() -> crawler, 3, Duration.ofMinutes(30), now::get);

        List<CrawlResult> first = loader.loadAll(List.of("https://a.test/", "https://bad.test/", "https://c.test/"));
        assertThat(first).extracting(CrawlResult::rootUrl)
                .containsExactly("https://a.test/", "https://bad.test/", "https://c.test/");
        assertThat(first.get(1).pages()).isEmpty();
        assertThat(calls).hasValue(3);

        // 成功的頁面走快取，剛失敗過的頁面暫時不重試
        assertThat(loader.loadAll(List.of("https://a.test/", "https://bad.test/")).get(1).failedUrls())
                .containsExactly("https://bad.test/");
        assertThat(calls).hasValue(3);

        // 失敗超過 10 分鐘後再試一次
        now.addAndGet(ParallelPageLoader.FAILURE_MEMORY.toNanos());
        loader.loadAll(List.of("https://a.test/", "https://bad.test/"));
        assertThat(calls).hasValue(4);

        // 超過 TTL 後重新讀取
        now.addAndGet(Duration.ofMinutes(31).toNanos());
        loader.loadAll(List.of("https://a.test/"));
        assertThat(calls).hasValue(5);
    }

    @Test
    void pagesNotLoadedWithinTheTimeLimitAreInterruptedAndCountAsFailed() {
        Crawler crawler = mock(Crawler.class);
        when(crawler.crawl(anyString())).thenAnswer(inv -> {
            String url = inv.getArgument(0);
            if (url.contains("slow")) {
                Thread.sleep(Duration.ofSeconds(30));
            }
            return ok(url);
        });
        ParallelPageLoader loader = new ParallelPageLoader(() -> crawler, 2, Duration.ofMinutes(30),
                Duration.ofMillis(300), 2);

        long start = System.nanoTime();
        List<CrawlResult> results = loader.loadAll(List.of("https://fast.test/", "https://slow.test/"));

        assertThat(results.get(0).pages()).hasSize(1);
        assertThat(results.get(1).pages()).isEmpty();
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(10));
    }

    @Test
    void pagesReadBeforeTheTimeLimitAreKeptButNotCached() {
        AtomicInteger rootFetches = new AtomicInteger();
        Crawler crawler = new Crawler(new HTMLHandler(url -> {
            if (url.endsWith("/slow")) {
                try {
                    Thread.sleep(Duration.ofSeconds(30));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new FetchException("中斷", e);
                }
            }
            rootFetches.incrementAndGet();
            return "<p>主頁內容</p><a href='/slow'>子頁</a>";
        }), new CrawlConfig(1, 3, 0, true));
        ParallelPageLoader loader = new ParallelPageLoader(() -> crawler, 1, Duration.ofMinutes(30),
                Duration.ofMillis(300), 1);

        CrawlResult result = loader.loadAll(List.of("https://a.test/")).get(0);

        // 子頁沒讀完，主頁仍保留
        assertThat(result.pages()).extracting(CrawledPage::url).containsExactly("https://a.test/");
        // 不完整的結果不快取，也不算失敗：下次重新讀取
        loader.loadAll(List.of("https://a.test/"));
        assertThat(rootFetches).hasValue(2);
    }

    @Test
    void readsAtMostMaxPerHostPagesOfTheSameSiteAtOnce() {
        Map<String, AtomicInteger> running = new ConcurrentHashMap<>();
        Map<String, AtomicInteger> peak = new ConcurrentHashMap<>();
        Crawler crawler = mock(Crawler.class);
        when(crawler.crawl(anyString())).thenAnswer(inv -> {
            String url = inv.getArgument(0);
            String host = java.net.URI.create(url).getHost();
            int now = running.computeIfAbsent(host, h -> new AtomicInteger()).incrementAndGet();
            peak.computeIfAbsent(host, h -> new AtomicInteger()).accumulateAndGet(now, Math::max);
            Thread.sleep(50);
            running.get(host).decrementAndGet();
            return ok(url);
        });
        // 8 個爬蟲可以同時跑，但同一個網站最多 1 頁
        ParallelPageLoader loader = new ParallelPageLoader(() -> crawler, 8, Duration.ofMinutes(30), null, 1);

        List<CrawlResult> results = loader.loadAll(List.of("https://wiki.test/a", "https://wiki.test/b",
                "https://wiki.test/c", "https://other.test/a", "https://other.test/b"));

        assertThat(results).allSatisfy(r -> assertThat(r.pages()).hasSize(1));
        assertThat(peak.get("wiki.test")).hasValue(1);
        assertThat(peak.get("other.test")).hasValue(1);
    }

    @Test
    void crawlerExceptionBecomesFailedResult() {
        Crawler crawler = mock(Crawler.class);
        when(crawler.crawl(anyString())).thenThrow(new IllegalStateException("boom"));
        ParallelPageLoader loader = new ParallelPageLoader(() -> crawler, 2, Duration.ofMinutes(30));

        List<CrawlResult> results = loader.loadAll(List.of("https://a.test/", "https://b.test/"));

        assertThat(results).hasSize(2).allSatisfy(r -> assertThat(r.pages()).isEmpty());
    }
}
