package com.group18.band.config;

import com.group18.band.crawler.CrawlConfig;
import com.group18.band.crawler.FixtureFetcher;
import com.group18.band.crawler.HybridFetcher;
import com.group18.band.crawler.JsoupFetcher;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 依 band.fetch-mode 選擇 HtmlFetcher。負責人：A
 */
class AppConfigTest {

    private static BandProperties withMode(String mode) {
        BandProperties.Crawl crawl = new BandProperties.Crawl(1, 15, 5000, 300, true, 30, "test-agent");
        return new BandProperties(mode, "fixtures", List.of(), crawl, new BandProperties.Search(10, 50));
    }

    @Test
    void choosesFetcherByMode() {
        assertThat(AppConfig.createFetcher(withMode("live"))).isInstanceOf(JsoupFetcher.class);
        assertThat(AppConfig.createFetcher(withMode("fixture"))).isInstanceOf(FixtureFetcher.class);
        assertThat(AppConfig.createFetcher(withMode(" Hybrid "))).isInstanceOf(HybridFetcher.class);
    }

    @Test
    void fixtureModeSkipsCrawlDelay() {
        assertThat(AppConfig.createCrawlConfig(withMode("fixture")).delayMs()).isZero();
        assertThat(AppConfig.createCrawlConfig(withMode(" FIXTURE ")).delayMs()).isZero();
    }

    @Test
    void liveAndHybridKeepConfiguredDelay() {
        assertThat(AppConfig.createCrawlConfig(withMode("live")).delayMs()).isEqualTo(300);
        assertThat(AppConfig.createCrawlConfig(withMode("hybrid")).delayMs()).isEqualTo(300);
        // 其他限制照設定值傳入
        assertThat(AppConfig.createCrawlConfig(withMode("hybrid")))
                .isEqualTo(new CrawlConfig(1, 15, 300, true));
    }

    @Test
    void unknownModeFailsFast() {
        assertThatThrownBy(() -> AppConfig.createFetcher(withMode("offline")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("offline");
    }
}
