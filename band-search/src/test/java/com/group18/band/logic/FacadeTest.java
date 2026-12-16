package com.group18.band.logic;

import com.group18.band.config.BandProperties;
import com.group18.band.crawler.CrawlService;
import com.group18.band.model.ParsedQuery;
import com.group18.band.model.RecommendRequest;
import com.group18.band.model.RankedPage;
import com.group18.band.model.Recommendation;
import com.group18.band.model.SearchResult;
import com.group18.band.query.QueryParser;
import com.group18.band.query.Scorer;
import com.group18.band.rank.RankingService;
import com.group18.band.rank.WebTreeBuilder;
import com.group18.band.recommend.DecisionTree;
import com.group18.band.related.RelatedPageFinder;
import com.group18.band.related.SpellingSuggester;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Facade 單元測試：確認 search／recommend 經由 Command 分派，並使用設定中的種子。負責人：A
 */
class FacadeTest {

    private QueryParser parser;
    private CrawlService crawlService;
    private RankingService rankingService;
    private DecisionTree decisionTree;
    private Facade facade;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        parser = mock(QueryParser.class);
        crawlService = mock(CrawlService.class);
        rankingService = mock(RankingService.class);
        decisionTree = mock(DecisionTree.class);
        ObjectProvider<QueryParser> parserProvider = mock(ObjectProvider.class);
        ObjectProvider<DecisionTree> treeProvider = mock(ObjectProvider.class);
        when(parserProvider.getObject()).thenReturn(parser);
        when(treeProvider.getObject()).thenReturn(decisionTree);
        BandProperties properties = new BandProperties("fixture", "fixtures", List.of("https://seed.test/"),
                null, new BandProperties.Search(10, 50));
        facade = new Facade(parserProvider, crawlService, mock(WebTreeBuilder.class), rankingService,
                mock(Scorer.class), treeProvider, properties, RelatedPageFinder.NONE, SpellingSuggester.NONE);
    }

    @Test
    void distributeExecutesCommand() {
        AbstractCommand<String> command = new AbstractCommand<>() {
            @Override
            public String execute() {
                return "done";
            }
        };
        assertThat(facade.distribute(command)).isEqualTo("done");
    }

    @Test
    void searchCrawlsConfiguredSeedsAndPassesK() {
        when(parser.parse("樂團")).thenReturn(new ParsedQuery("樂團", List.of()));
        when(rankingService.score(anyList(), any())).thenReturn(IntStream.range(0, 9)
                .mapToObj(i -> new RankedPage(0, "https://seed.test/" + i, "頁" + i, 9 - i, 9 - i, Map.of(), List.of()))
                .toList());

        SearchResult result = facade.search("樂團", 7);

        assertThat(result.query()).isEqualTo("樂團");
        verify(crawlService).getOrCrawlAll(List.of("https://seed.test/"));
        assertThat(result.results()).hasSize(7);
    }

    @Test
    void recommendDelegatesToDecisionTree() {
        RecommendRequest req = new RecommendRequest("works", null, null, "落日飛車");
        Recommendation rec = new Recommendation(true, List.of(), List.of("成名曲"), "落日飛車 成名曲", "認識代表作");
        when(decisionTree.evaluate(req)).thenReturn(rec);

        assertThat(facade.recommend(req)).isSameAs(rec);
    }
}
