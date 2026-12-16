package com.group18.band.rank;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RankHeapTest {

    @Test
    void nonPositiveCapacityRetainsNoNodes() {
        RankHeap<WebNode> zeroCapacity = RankHeap.forNodes(0);
        zeroCapacity.insert(node("a", 10));
        assertThat(zeroCapacity.getTopK()).isEmpty();

        RankHeap<WebNode> negativeCapacity = RankHeap.forNodes(-3);
        negativeCapacity.insert(node("b", 20));
        assertThat(negativeCapacity.getTopK()).isEmpty();
    }

    @Test
    void returnsAllCandidatesInRankOrderWhenFewerThanCapacity() {
        RankHeap<WebNode> heap = RankHeap.forNodes(5);
        heap.insert(node("b", 3));
        heap.insert(node("c", 1));
        heap.insert(node("a", 3));

        assertThat(urls(heap.getTopK())).containsExactly("a", "b", "c");
    }

    @Test
    void keepsOnlyTheBestCandidatesWhenOverCapacity() {
        RankHeap<WebNode> heap = RankHeap.forNodes(3);
        heap.insert(node("a", 2));
        heap.insert(node("b", 9));
        heap.insert(node("c", 5));
        heap.insert(node("d", 7));
        heap.insert(node("e", 9));

        assertThat(urls(heap.getTopK())).containsExactly("b", "e", "d");
    }

    @Test
    void ordersEqualScoresByUrlAscending() {
        RankHeap<WebNode> heap = RankHeap.forNodes(4);
        heap.insert(node("z", 8));
        heap.insert(node("c", 8));
        heap.insert(node("a", 8));
        heap.insert(node("m", 8));

        assertThat(urls(heap.getTopK())).containsExactly("a", "c", "m", "z");
    }

    @Test
    void matchesFullSortForOneThousandRandomCandidates() {
        Random random = new Random(1806);
        List<Candidate> candidates = new ArrayList<>();
        RankHeap<WebNode> heap = RankHeap.forNodes(37);

        for (int i = 0; i < 1_000; i++) {
            Candidate candidate = new Candidate(
                    String.format(Locale.ROOT, "https://example.test/%04d", i),
                    random.nextInt(201) - 100);
            candidates.add(candidate);
            heap.insert(node(candidate.url(), candidate.score()));
        }

        List<String> expected = candidates.stream()
                .sorted(Comparator.comparingDouble(Candidate::score).reversed()
                        .thenComparing(Candidate::url))
                .limit(37)
                .map(Candidate::url)
                .toList();

        assertThat(urls(heap.getTopK())).containsExactlyElementsOf(expected);
    }

    @Test
    void getTopKDrainsHeap() {
        RankHeap<WebNode> heap = RankHeap.forNodes(2);
        heap.insert(node("a", 1));

        assertThat(heap.getTopK()).hasSize(1);
        assertThat(heap.getTopK()).isEmpty();

        heap.insert(node("b", 2));
        assertThat(urls(heap.getTopK())).containsExactly("b");
    }

    private static WebNode node(String url, double score) {
        WebNode node = mock(WebNode.class);
        when(node.getUrl()).thenReturn(url);
        when(node.getSum()).thenReturn(score);
        return node;
    }

    private static List<String> urls(List<WebNode> nodes) {
        return nodes.stream().map(WebNode::getUrl).toList();
    }

    private record Candidate(String url, double score) {
    }
}
