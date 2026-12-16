package com.group18.band.rank;

import com.group18.band.model.Keyword;
import com.group18.band.model.RankedPage;
import com.group18.band.model.ScoreDetail;
import com.group18.band.query.Scorer;
import org.junit.jupiter.api.Test;

import java.util.List;


import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

class RankingServiceTest {

    private final RankingService rankingService = new RankingService();
    private final Scorer scorer = new Scorer();
    private final List<Keyword> keywords = List.of(new Keyword("x", 1));
    private final PageScorer scoreText = (title, text) -> scorer.score(text, keywords);

    @Test
    void ranksTreesByDescendingScore() {
        WebTree lowerScoringTree = new WebTree(new WebNode("https://example.com/low", "Low", "x"));
        WebTree higherScoringTree = new WebTree(new WebNode("https://example.com/high", "High", "x x"));

        List<RankedPage> results = rankingService.rank(
                List.of(lowerScoringTree, higherScoringTree), scoreText, 2);

        assertEquals(List.of("https://example.com/high", "https://example.com/low"),
                results.stream().map(RankedPage::url).toList());
        assertEquals(List.of(2.0, 1.0), results.stream().map(RankedPage::totalScore).toList());
    }

    @Test
    void scoreKeepsEveryTreeWithHitsInInputOrderWithoutRanking() {
        List<RankedPage> scored = rankingService.score(List.of(
                new WebTree(new WebNode("https://example.com/low", "Low", "x")),
                new WebTree(new WebNode("https://example.com/none", "None", "y")),
                new WebTree(new WebNode("https://example.com/high", "High", "x x"))), scoreText);

        assertEquals(List.of("https://example.com/low", "https://example.com/high"),
                scored.stream().map(RankedPage::url).toList());
        assertEquals(List.of(0, 0), scored.stream().map(RankedPage::rank).toList());
        assertEquals(List.of(1.0, 2.0), scored.stream().map(RankedPage::totalScore).toList());
    }

    @Test
    void includesOnlyThreeHighestScoringPositiveChildren() {
        WebNode root = new WebNode("https://example.com/root", "Root", "");
        root.addChild(new WebNode("https://example.com/child-1", "Child 1", "x x x x x"));
        root.addChild(new WebNode("https://example.com/child-2", "Child 2", "x x x x"));
        root.addChild(new WebNode("https://example.com/child-3", "Child 3", "x x x"));
        root.addChild(new WebNode("https://example.com/child-4", "Child 4", "x x"));
        root.addChild(new WebNode("https://example.com/child-5", "Child 5", ""));

        List<RankedPage> results = rankingService.rank(List.of(new WebTree(root)), scoreText, 1);

        assertEquals(1, results.size());
        assertEquals(3, results.get(0).topChildren().size());
        assertEquals(List.of(
                        "https://example.com/child-1",
                        "https://example.com/child-2",
                        "https://example.com/child-3"),
                results.get(0).topChildren().stream().map(child -> child.url()).toList());
        assertEquals(List.of(5.0, 4.0, 3.0),
                results.get(0).topChildren().stream().map(child -> child.totalScore()).toList());
    }

    @Test
    void ranksOnlyRootWhenChildHasHigherOwnScore() {
        WebNode root = new WebNode("https://example.com/root", "Root", "x");
        root.addChild(new WebNode("https://example.com/child", "Child", "x x x"));

        List<RankedPage> results = rankingService.rank(List.of(new WebTree(root)), scoreText, 10);

        assertEquals(1, results.size());
        assertEquals("https://example.com/root", results.get(0).url());
        assertEquals(1.0, results.get(0).ownScore());
        assertEquals(2.5, results.get(0).totalScore());
    }

    @Test
    void childThatIsAlsoASeedKeepsItsOwnRankButIsNotAddedToItsParent() {
        // 大港開唱底下連到落日飛車的頁面，而落日飛車本身也是種子；網址寫法不同但正規化後相同
        WebNode festival = new WebNode("https://fest.test/", "Fest", "x");
        festival.addChild(new WebNode("https://Band.test/#news", "Band copy", "x x x x"));
        festival.addChild(new WebNode("https://fest.test/lineup", "Lineup", "x x"));
        WebNode band = new WebNode("https://band.test/", "Band", "x x x x");

        List<RankedPage> results = rankingService.rank(
                List.of(new WebTree(festival), new WebTree(band)), scoreText, 10);

        assertEquals(List.of("https://band.test/", "https://fest.test/"),
                results.stream().map(RankedPage::url).toList());
        // 大港 = 1 + 0.5 × 2（只有 lineup），重複的種子頁不加分也不加命中次數
        assertEquals(2.0, results.get(1).totalScore());
        assertEquals(java.util.Map.of("x", 3), results.get(1).hits());
        assertEquals(List.of("https://fest.test/lineup"),
                results.get(1).topChildren().stream().map(child -> child.url()).toList());
        assertEquals(4.0, results.get(0).totalScore());
    }

    @Test
    void wikipediaVariantOfASeedIsNotAddedToItsParent() {
        WebNode band = new WebNode("https://zh.wikipedia.org/zh-tw/%E5%91%8A%E4%BA%94%E4%BA%BA", "Band", "x x");
        band.addChild(new WebNode("https://zh.wikipedia.org/wiki/%E5%91%8A%E4%BA%94%E4%BA%BA", "Same page", "x x"));
        band.addChild(new WebNode("https://zh.m.wikipedia.org/zh-hk/%E5%91%8A%E4%BA%94%E4%BA%BA", "Same", "x x"));

        List<RankedPage> results = rankingService.rank(List.of(new WebTree(band)), scoreText, 10);

        assertEquals(2.0, results.get(0).totalScore());
        assertEquals(List.of(), results.get(0).topChildren());
    }

    @Test
    void returnsEmptyListWhenKIsNotPositive() {
        WebTree tree = new WebTree(new WebNode("https://example.com/root", "Root", "x"));

        assertDoesNotThrow(() ->
                assertEquals(List.of(), rankingService.rank(List.of(tree), scoreText, 0)));
        assertDoesNotThrow(() ->
                assertEquals(List.of(), rankingService.rank(List.of(tree), scoreText, -1)));
    }
}
