package com.group18.band.related;

import com.group18.band.crawler.Crawler;
import com.group18.band.model.CrawlResult;
import com.group18.band.model.CrawledPage;
import com.group18.band.model.PageContent;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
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

        // 成功的頁面走快取，失敗的頁面重新讀取
        loader.loadAll(List.of("https://a.test/", "https://bad.test/"));
        assertThat(calls).hasValue(4);

        // 超過 TTL 後重新讀取
        now.addAndGet(Duration.ofMinutes(31).toNanos());
        loader.loadAll(List.of("https://a.test/"));
        assertThat(calls).hasValue(5);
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
