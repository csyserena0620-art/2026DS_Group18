package com.group18.band.rank;

import com.group18.band.model.ChildLink;
import com.group18.band.model.RankedPage;
import com.group18.band.model.ScoreDetail;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.mockito.MockedConstruction;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RankingServiceTest {

    @Test
    void ranksOnlyPositiveRootsAndSelectsTopThreeDirectChildren() {
        WebNode firstRoot = node("root-1", "Root 1", 20, 4, Map.of("band", 3));
        WebNode secondRoot = node("root-2", "Root 2", 12, 12, Map.of("live", 2));
        WebNode zeroRoot = node("root-zero", "Zero root", 0, 0, Map.of());
        WebNode firstChild = node("child-first", "First", 10, 10, Map.of());
        WebNode tiedChildZ = node("child-z", "Z", 8, 8, Map.of());
        WebNode tiedChildA = node("child-a", "A", 8, 8, Map.of());
        WebNode zeroChild = node("child-zero", "Zero child", 0, 0, Map.of());
        WebNode highScoringChild = node("child-high", "High child", 100, 100, Map.of());
        when(firstRoot.getChildren())
                .thenReturn(List.of(firstChild, tiedChildZ, tiedChildA, zeroChild));
        when(secondRoot.getChildren()).thenReturn(List.of());
        when(zeroRoot.getChildren()).thenReturn(List.of(highScoringChild));

        WebTree firstTree = treeWithRoot(firstRoot);
        WebTree secondTree = treeWithRoot(secondRoot);
        WebTree zeroTree = treeWithRoot(zeroRoot);
        Function<String, ScoreDetail> scorer = text -> new ScoreDetail(1, Map.of("test", 1));

        try (MockedConstruction<RankHeap> heaps = mockConstruction(
                RankHeap.class,
                (heap, context) -> when(heap.getTopK()).thenReturn(List.of(firstRoot, secondRoot)))) {
            List<RankedPage> results = new RankingService().rank(
                    Arrays.asList(firstTree, null, zeroTree, secondTree), scorer, 2);

            assertThat(results).containsExactly(
                    new RankedPage(1, "root-1", "Root 1", 20, 4, Map.of("band", 3), List.of(
                            new ChildLink("child-first", "First", 10),
                            new ChildLink("child-a", "A", 8),
                            new ChildLink("child-z", "Z", 8))),
                    new RankedPage(2, "root-2", "Root 2", 12, 12, Map.of("live", 2), List.of()));

            assertThat(heaps.constructed()).hasSize(1);
            RankHeap heap = heaps.constructed().get(0);
            InOrder calls = inOrder(heap);
            calls.verify(heap).insert(firstRoot);
            calls.verify(heap).insert(secondRoot);
            calls.verify(heap).getTopK();
            verify(heap, times(2)).insert(org.mockito.ArgumentMatchers.any(WebNode.class));
            verify(firstTree).applyScores(scorer);
            verify(zeroTree).applyScores(scorer);
            verify(secondTree).applyScores(scorer);
        }
    }

    private static WebTree treeWithRoot(WebNode root) {
        WebTree tree = mock(WebTree.class);
        when(tree.root()).thenReturn(root);
        return tree;
    }

    private static WebNode node(
            String url, String title, double sum, double ownScore, Map<String, Integer> hits) {
        WebNode node = mock(WebNode.class);
        when(node.getUrl()).thenReturn(url);
        when(node.getTitle()).thenReturn(title);
        when(node.getSum()).thenReturn(sum);
        when(node.getOwnScore()).thenReturn(ownScore);
        when(node.getTotalHits()).thenReturn(hits);
        return node;
    }
}
