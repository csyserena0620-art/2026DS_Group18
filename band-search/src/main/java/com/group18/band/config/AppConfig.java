package com.group18.band.config;

import com.group18.band.crawler.CrawlConfig;
import com.group18.band.crawler.CrawlService;
import com.group18.band.crawler.Crawler;
import com.group18.band.crawler.FixtureFetcher;
import com.group18.band.crawler.HTMLHandler;
import com.group18.band.crawler.HtmlFetcher;
import com.group18.band.crawler.HybridFetcher;
import com.group18.band.crawler.JsoupFetcher;
import com.group18.band.query.QueryParser;
import com.group18.band.query.Scorer;
import com.group18.band.query.ScoringRules;
import com.group18.band.query.WeightTable;
import com.group18.band.rank.RankingService;
import com.group18.band.rank.WebTreeBuilder;
import com.group18.band.recommend.DecisionTree;
import com.group18.band.related.FirstMatchFinder;
import com.group18.band.related.HttpTransport;
import com.group18.band.related.ParallelPageLoader;
import com.group18.band.related.RelatedPageFinder;
import com.group18.band.related.SpellingSuggester;
import com.group18.band.related.TavilyFinder;
import com.group18.band.related.WikipediaFinder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 唯一負責組裝各模組物件的地方（crawler、query、rank、recommend 都是純 Java 類別）。負責人：A
 *
 * <p>WeightTable、QueryParser、DecisionTree 標記 {@code @Lazy}：在 C、D 完成前，
 * {@code WeightTable.defaults()} 與 {@code DecisionTree.defaultTree()} 會拋出例外，
 * 延後到第一次查詢才建立，才不會讓整個應用程式無法啟動。
 */
@Configuration
@EnableConfigurationProperties({BandProperties.class, RelatedProperties.class})
public class AppConfig {

    private static final Logger LOG = LoggerFactory.getLogger(AppConfig.class);

    @Bean
    public HtmlFetcher htmlFetcher(BandProperties properties) {
        return createFetcher(properties);
    }

    /** 依 band.fetch-mode（live｜fixture｜hybrid，不分大小寫）建立對應的 HtmlFetcher。 */
    static HtmlFetcher createFetcher(BandProperties properties) {
        return switch (fetchMode(properties)) {
            case "live" -> liveFetcher(properties);
            case "fixture" -> new FixtureFetcher(properties.fixtureDir());
            case "hybrid" -> new HybridFetcher(liveFetcher(properties), new FixtureFetcher(properties.fixtureDir()));
            default -> throw new IllegalStateException(
                    "band.fetch-mode 必須是 live、fixture 或 hybrid，目前為：" + properties.fetchMode());
        };
    }

    /** band.fetch-mode 去除前後空白並轉小寫；未設定時回傳空字串。 */
    private static String fetchMode(BandProperties properties) {
        return properties.fetchMode() == null ? "" : properties.fetchMode().trim().toLowerCase(Locale.ROOT);
    }

    private static HtmlFetcher liveFetcher(BandProperties properties) {
        return new JsoupFetcher(properties.crawl().timeoutMs(), properties.crawl().userAgent());
    }

    @Bean
    public HTMLHandler htmlHandler(HtmlFetcher fetcher) {
        return new HTMLHandler(fetcher);
    }

    @Bean
    public Crawler crawler(HTMLHandler handler, BandProperties properties) {
        return new Crawler(handler, createCrawlConfig(properties));
    }

    /**
     * 爬蟲限制。fixture 模式只讀 classpath 上的快照，不會連到任何網站，
     * 因此不需要禮貌性等待，delayMs 一律為 0；live／hybrid 仍使用 band.crawl.delay-ms。
     */
    static CrawlConfig createCrawlConfig(BandProperties properties) {
        BandProperties.Crawl c = properties.crawl();
        long delayMs = "fixture".equals(fetchMode(properties)) ? 0 : c.delayMs();
        return new CrawlConfig(c.maxDepth(), c.maxPagesPerRoot(), delayMs, c.sameHostOnly());
    }

    @Bean
    public CrawlService crawlService(Crawler crawler, BandProperties properties,
                                     @Value("${band.crawl.search-wait-ms:8000}") long searchWaitMs) {
        return new CrawlService(crawler, Duration.ofMinutes(properties.crawl().cacheTtlMinutes()),
                Duration.ofMillis(searchWaitMs));
    }

    /** live／hybrid 模式啟動後就在背景爬種子，第一次搜尋不用等；fixture 模式讀快照很快，不需要。 */
    @Bean
    public ApplicationRunner seedPreloader(CrawlService crawlService, BandProperties properties) {
        return args -> {
            if (!"fixture".equals(fetchMode(properties))) {
                crawlService.preload(properties.seeds());
            }
        };
    }

    /**
     * 關鍵字沒命中種子網站時，到外部找相關的音樂頁面：有 Tavily key 時先用 Tavily，沒結果再用維基百科。
     *
     * <p>外部頁面一律連網讀取（不受 fetch-mode 影響），由 ParallelPageLoader 同時讀取並快取，不與種子網站的快取混在一起。
     * 為了減少對外部網站的負擔：
     * <ul>
     *   <li>Tavily 只有前 band.related.tavily-crawl-top 筆自己讀取，並往下爬 band.related.max-children 個同網站子頁；
     *       其餘直接用 Tavily 回傳的全文，不連線；同一個查詢在快取時間內不重複呼叫 Tavily；</li>
     *   <li>維基百科條目只讀單頁（條目本身已經很完整）；</li>
     *   <li>同一個網站同時最多讀 band.related.max-per-host 頁，爬蟲之間的間隔沿用 band.crawl.delay-ms，並遵守 robots.txt；</li>
     *   <li>超過 band.related.load-timeout-ms 還沒讀完的頁面改用搜尋引擎給的內文，避免整個搜尋被拖慢。</li>
     * </ul>
     */
    @Bean
    public RelatedPageFinder relatedPageFinder(RelatedProperties related, BandProperties properties,
                                               WebTreeBuilder treeBuilder) {
        if (!related.enabled()) {
            return RelatedPageFinder.NONE;
        }
        BandProperties.Crawl c = properties.crawl();
        HttpTransport http = HttpTransport.jdk(c.timeoutMs(), c.userAgent());
        Duration cacheTtl = Duration.ofMinutes(c.cacheTtlMinutes());
        Duration timeLimit = Duration.ofMillis(related.loadTimeoutMs());
        CrawlConfig withChildren = externalCrawlConfig(related, c);
        CrawlConfig singlePage = new CrawlConfig(0, 1, 0, true);
        ParallelPageLoader treeLoader = new ParallelPageLoader(
                () -> new Crawler(new HTMLHandler(liveFetcher(properties)), withChildren),
                related.parallelism(), cacheTtl, timeLimit, related.maxPerHost());
        ParallelPageLoader pageLoader = new ParallelPageLoader(
                () -> new Crawler(new HTMLHandler(liveFetcher(properties)), singlePage),
                related.parallelism(), cacheTtl, timeLimit, related.maxPerHost());

        List<RelatedPageFinder> finders = new ArrayList<>();
        if (related.hasTavilyKey()) {
            finders.add(new TavilyFinder(http, related.tavilyApiKey().trim(), related.tavilyMaxResults(), treeLoader,
                    treeBuilder, related.tavilyCrawlTop(), cacheTtl));
            LOG.info("相關音樂搜尋：已讀到 TAVILY_API_KEY，先用 Tavily，沒結果再用維基百科");
        } else {
            LOG.info("相關音樂搜尋：沒有設定 TAVILY_API_KEY，只用維基百科");
        }
        finders.add(new WikipediaFinder(http, pageLoader, treeBuilder, related.maxPages()));
        return new FirstMatchFinder(finders);
    }

    /**
     * 自己的字典給不出拼字建議時參考的外部建議：維基百科搜尋的 searchinfo.suggestion。
     * band.related.enabled 或 band.related.spelling-suggest 為 false 時不連網、不提供。
     */
    @Bean
    public SpellingSuggester spellingSuggester(RelatedProperties related, BandProperties properties) {
        if (!related.enabled() || !related.spellingSuggest()) {
            return SpellingSuggester.NONE;
        }
        BandProperties.Crawl c = properties.crawl();
        return WikipediaFinder.suggester(HttpTransport.jdk(c.timeoutMs(), c.userAgent()));
    }

    /** 外部頁面：有子頁時深度 1，每頁最多「1 ＋ 子頁數」頁、只爬同網站，等待間隔沿用 band.crawl.delay-ms。 */
    static CrawlConfig externalCrawlConfig(RelatedProperties related, BandProperties.Crawl c) {
        int children = Math.max(0, related.maxChildren());
        return new CrawlConfig(children > 0 ? 1 : 0, 1 + children, c.delayMs(), true);
    }

    /** band.scoring-rules：optimized（預設）或 proposal（計畫書基準），見 {@link ScoringRules}。 */
    @Bean
    public ScoringRules scoringRules(@Value("${band.scoring-rules:optimized}") String name) {
        ScoringRules rules = ScoringRules.named(name);
        LOG.info("計分規則：{}", rules.name());
        return rules;
    }

    @Bean
    @Lazy
    public WeightTable weightTable(ScoringRules rules) {
        return rules.weightTable();
    }

    /** 依賴 WeightTable，因此也必須延後建立。 */
    @Bean
    @Lazy
    public QueryParser queryParser(WeightTable weights, ScoringRules rules) {
        return new QueryParser(weights, rules.synonymTable());
    }

    @Bean
    public Scorer scorer(ScoringRules rules) {
        return rules.scorer();
    }

    @Bean
    public WebTreeBuilder webTreeBuilder() {
        return new WebTreeBuilder();
    }

    @Bean
    public RankingService rankingService(ScoringRules rules) {
        return new RankingService(rules.childWeight(), rules.skipSeedChildren(), rules.capChildren());
    }

    @Bean
    @Lazy
    public DecisionTree decisionTree() {
        return DecisionTree.defaultTree();
    }
}
