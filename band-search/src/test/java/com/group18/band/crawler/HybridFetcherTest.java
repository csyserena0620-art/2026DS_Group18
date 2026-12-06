package com.group18.band.crawler;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HybridFetcherTest {

    private static final String URL = "https://unit.test/";

    @Test
    void returnsPrimaryContentWithoutCallingFallback() throws FetchException {
        var fetcher = new HybridFetcher(url -> "即時頁面：" + url, url -> {
            throw new AssertionError("主要來源成功時不應讀取快照");
        });

        assertThat(fetcher.fetch(URL)).isEqualTo("即時頁面：" + URL);
    }

    @Test
    void forwardsTheSameUrlToFallbackAfterAFetchFailure() throws FetchException {
        var fetcher = new HybridFetcher(url -> {
            throw new FetchException("連線逾時");
        }, url -> "快照：" + url);

        assertThat(fetcher.fetch(URL)).isEqualTo("快照：" + URL);
    }

    @Test
    void reportsBothFailuresAndPreservesTheirCauses() {
        var primary = new FetchException("連線逾時");
        var fallback = new FetchException("缺少快照");
        var fetcher = new HybridFetcher(url -> {
            throw primary;
        }, url -> {
            throw fallback;
        });

        assertThatThrownBy(() -> fetcher.fetch(URL))
                .isInstanceOf(FetchException.class)
                .hasMessageContainingAll(URL, "連線逾時", "缺少快照")
                .hasCause(primary)
                .satisfies(failure -> assertThat(failure.getSuppressed()).containsExactly(fallback));
    }
}
