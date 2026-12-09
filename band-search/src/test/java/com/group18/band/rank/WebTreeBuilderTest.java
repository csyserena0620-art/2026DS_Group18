package com.group18.band.rank;

import com.group18.band.model.CrawlResult;
import com.group18.band.model.CrawledPage;
import com.group18.band.model.PageContent;
import org.junit.jupiter.api.Test;
import org.mockito.MockedConstruction;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class WebTreeBuilderTest {

    private final WebTreeBuilder builder = new WebTreeBuilder();

    @Test
    void returnsNullWhenThereAreNoPages() {
        CrawlResult result = new CrawlResult("root", List.of(), List.of("root"));

        try (MockedConstruction<WebNode> nodes = mockConstruction(WebNode.class);
             MockedConstruction<WebTree> trees = mockConstruction(WebTree.class)) {
            assertThat(builder.build(result)).isNull();
            assertThat(nodes.constructed()).isEmpty();
            assertThat(trees.constructed()).isEmpty();
        }
    }

    @Test
    void buildsBfsParentsAndAttachesUnknownParentsToRoot() {
        CrawlResult result = new CrawlResult("root", List.of(
                page("root", null, 0),
                page("child", "root", 1),
                page("grandchild", "child", 2),
                page("orphan", "missing-parent", 1)), List.of());
        List<List<Object>> nodeArguments = new ArrayList<>();
        List<List<Object>> treeArguments = new ArrayList<>();

        try (MockedConstruction<WebNode> nodes = mockConstruction(WebNode.class,
                     (mock, context) -> {
                         nodeArguments.add(new ArrayList<>(context.arguments()));
                         when(mock.getUrl()).thenReturn((String) context.arguments().get(0));
                     });
             MockedConstruction<WebTree> trees = mockConstruction(WebTree.class,
                     (mock, context) -> treeArguments.add(new ArrayList<>(context.arguments())))) {
            WebTree tree = builder.build(result);
            List<WebNode> builtNodes = nodes.constructed();

            assertThat(builtNodes).hasSize(4);
            assertThat(nodeArguments.get(0)).containsExactly("root", "Title root", "Body root");
            verify(builtNodes.get(0)).addChild(builtNodes.get(1));
            verify(builtNodes.get(1)).addChild(builtNodes.get(2));
            verify(builtNodes.get(0)).addChild(builtNodes.get(3));

            assertThat(tree).isSameAs(trees.constructed().get(0));
            assertThat(treeArguments.get(0)).containsExactly(builtNodes.get(0));
        }
    }

    private static CrawledPage page(String url, String parentUrl, int depth) {
        return new CrawledPage(url, parentUrl, depth,
                new PageContent(url, "Title " + url, "Body " + url, List.of()));
    }
}
