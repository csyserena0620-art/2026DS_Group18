package com.group18.band.rank;

import com.group18.band.model.Keyword;
import com.group18.band.model.RankedPage;
import com.group18.band.model.ScoreDetail;
import com.group18.band.query.Scorer;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

class RankingServiceTest {

    private final RankingService rankingService = new RankingService();
    private final Scorer scorer = new Scorer();
    private final List<Keyword> keywords = List.of(new Keyword("x", 1));
    private final Function<String, ScoreDetail> scoreText = text -> scorer.score(text, keywords);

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
        assertEquals(4.0, results.get(0).totalScore());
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
