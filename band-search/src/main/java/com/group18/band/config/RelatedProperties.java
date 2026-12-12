package com.group18.band.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * application.properties 中 band.related.* 的設定：關鍵字沒命中種子網站時，到外部找相關的音樂頁面。
 *
 * @param enabled          是否啟用（測試時關閉，避免連網）
 * @param maxPages         維基百科最多取幾個條目
 * @param tavilyApiKey     Tavily API key；空白時只用維基百科
 * @param tavilyMaxResults Tavily 最多取幾筆結果（Tavily 上限 20）
 * @param tavilyCrawlTop   Tavily 排名前幾筆由我們自己讀取並往下爬子頁；其餘直接用 Tavily 回傳的全文，不連線
 * @param maxChildren      自己讀取的外部頁面往下爬幾個子頁（0 表示只讀該頁）
 * @param parallelism      同時讀取幾個外部頁面
 * @param maxPerHost       同一個網站同時最多讀幾個頁面
 * @param loadTimeoutMs    讀取外部頁面最多等多久（毫秒）；逾時的頁面改用搜尋引擎給的內文
 * @param spellingSuggest  自己的字典給不出拼字建議時，是否參考維基百科搜尋的拼字建議（需要連網）
 */
@ConfigurationProperties("band.related")
public record RelatedProperties(@DefaultValue("true") boolean enabled,
                                @DefaultValue("5") int maxPages,
                                @DefaultValue("") String tavilyApiKey,
                                @DefaultValue("15") int tavilyMaxResults,
                                @DefaultValue("3") int tavilyCrawlTop,
                                @DefaultValue("2") int maxChildren,
                                @DefaultValue("4") int parallelism,
                                @DefaultValue("2") int maxPerHost,
                                @DefaultValue("4000") int loadTimeoutMs,
                                @DefaultValue("true") boolean spellingSuggest) {

    public boolean hasTavilyKey() {
        return tavilyApiKey != null && !tavilyApiKey.isBlank();
    }
}
