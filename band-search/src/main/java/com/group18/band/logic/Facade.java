package com.group18.band.logic;

import com.group18.band.config.BandProperties;
import com.group18.band.crawler.CrawlService;
import com.group18.band.model.RecommendRequest;
import com.group18.band.model.Recommendation;
import com.group18.band.model.SearchResult;
import com.group18.band.query.QueryParser;
import com.group18.band.query.Scorer;
import com.group18.band.query.SpellingCorrector;
import com.group18.band.query.WeightTable;
import com.group18.band.rank.RankingService;
import com.group18.band.rank.WebTreeBuilder;
import com.group18.band.recommend.DecisionTree;
import com.group18.band.related.RelatedPageFinder;
import com.group18.band.related.SpellingSuggester;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

/**
 * 系統唯一入口（Facade Pattern）。Spring 的 @Service 預設為 singleton scope，
 * 由容器保證整個應用程式只有一個實體（Singleton Pattern）。負責人：A
 *
 * <p>QueryParser 與 DecisionTree 是 {@code @Lazy} Bean（見 AppConfig），這裡用 ObjectProvider
 * 在第一次使用時才取得，避免啟動時就建立它們。
 */
@Service
public class Facade {

    private final ObjectProvider<QueryParser> parser;
    private final CrawlService crawlService;
    private final WebTreeBuilder treeBuilder;
    private final RankingService rankingService;
    private final Scorer scorer;
    private final ObjectProvider<DecisionTree> decisionTree;
    private final BandProperties properties;
    private final RelatedPageFinder relatedFinder;
    private final SpellingSuggester spellingSuggester;

    public Facade(ObjectProvider<QueryParser> parser, CrawlService crawlService, WebTreeBuilder treeBuilder,
                  RankingService rankingService, Scorer scorer, ObjectProvider<DecisionTree> decisionTree,
                  BandProperties properties, RelatedPageFinder relatedFinder, SpellingSuggester spellingSuggester) {
        this.spellingSuggester = spellingSuggester;
        this.parser = parser;
        this.crawlService = crawlService;
        this.treeBuilder = treeBuilder;
        this.rankingService = rankingService;
        this.scorer = scorer;
        this.decisionTree = decisionTree;
        this.properties = properties;
        this.relatedFinder = relatedFinder;
    }

    /** 依傳入的指令分派執行。 */
    public <T> T distribute(AbstractCommand<T> command) {
        return command.execute();
    }

    public SearchResult search(String q, int k) {
        return search(q, k, false);
    }

    /** @param extended 延伸模式：另外以外部搜尋結果作為候選網頁 */
    public SearchResult search(String q, int k, boolean extended) {
        QueryParser queryParser = parser.getObject();
        // 拼錯的樂團名：唸起來差不多就直接修正，其餘提示「你是不是要找：…」
        SpellingAdvisor spelling = new SpellingAdvisor(queryParser, SpellingCorrector.defaults(), spellingSuggester,
                WeightTable.defaults());
        return distribute(new SearchBandCommand(q, k, queryParser, crawlService, treeBuilder,
                rankingService, scorer, properties.seeds(), relatedFinder, extended).withSpellingAdvisor(spelling));
    }

    public Recommendation recommend(RecommendRequest req) {
        return distribute(new RecommendCommand(req, decisionTree.getObject()));
    }
}
