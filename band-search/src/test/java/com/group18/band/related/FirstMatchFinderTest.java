package com.group18.band.related;

import com.group18.band.rank.WebNode;
import com.group18.band.rank.WebTree;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class FirstMatchFinderTest {

    private static final WebTree TAVILY_PAGE = new WebTree(new WebNode("https://t.test/", "t", "t"));
    private static final WebTree WIKI_PAGE = new WebTree(new WebNode("https://w.test/", "w", "w"));

    @Test
    void usesFirstFinderWithResults() {
        RelatedPageFinder finder = new FirstMatchFinder(List.of((terms, topic) -> List.of(TAVILY_PAGE), (terms, topic) -> List.of(WIKI_PAGE)));
        assertThat(finder.find(List.of("x"), Topic.MUSIC)).containsExactly(TAVILY_PAGE);
    }

    @Test
    void fallsBackWhenEarlierFinderIsEmptyOrThrows() {
        RelatedPageFinder empty = (terms, topic) -> List.of();
        RelatedPageFinder throwing = (terms, topic) -> {
            throw new IllegalStateException("boom");
        };

        assertThat(new FirstMatchFinder(List.of(empty, (terms, topic) -> List.of(WIKI_PAGE))).find(List.of("x"), Topic.MUSIC))
                .containsExactly(WIKI_PAGE);
        assertThat(new FirstMatchFinder(List.of(throwing, (terms, topic) -> List.of(WIKI_PAGE))).find(List.of("x"), Topic.MUSIC))
                .containsExactly(WIKI_PAGE);
        assertThat(new FirstMatchFinder(List.of(empty, throwing)).find(List.of("x"), Topic.MUSIC)).isEmpty();
    }

    @Test
    void noneFinderReturnsNothing() {
        assertThat(RelatedPageFinder.NONE.find(List.of("x"), Topic.MUSIC)).isEmpty();
    }
}
