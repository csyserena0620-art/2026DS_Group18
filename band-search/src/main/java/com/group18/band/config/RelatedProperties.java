package com.group18.band.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * application.properties 中 band.related.* 的設定：關鍵字沒命中種子網站時，到外部找相關的音樂頁面。
 *
 * @param enabled      是否啟用（測試時關閉，避免連網）
 * @param maxPages     最多取幾個外部頁面
 * @param tavilyApiKey Tavily API key；空白時只用維基百科
 */
@ConfigurationProperties("band.related")
public record RelatedProperties(@DefaultValue("true") boolean enabled,
                                @DefaultValue("5") int maxPages,
                                @DefaultValue("") String tavilyApiKey) {

    public boolean hasTavilyKey() {
        return tavilyApiKey != null && !tavilyApiKey.isBlank();
    }
}
