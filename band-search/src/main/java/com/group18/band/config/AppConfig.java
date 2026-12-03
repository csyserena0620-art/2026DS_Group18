package com.group18.band.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * 唯一負責組裝各模組物件的地方（crawler、query、rank、recommend 都是純 Java 類別）。負責人：A
 *
 * <p>TODO(A) 任務 2：依 band.fetch-mode 建立 HtmlFetcher，並以 @Bean 組裝 HTMLHandler、Crawler、
 * CrawlService、QueryParser、Scorer、WebTreeBuilder、RankingService、DecisionTree。
 */
@Configuration
@EnableConfigurationProperties(BandProperties.class)
public class AppConfig {
}
