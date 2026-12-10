package com.group18.band.rank;

import com.group18.band.model.ScoreDetail;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class WebTreeTest {

    @Test
    void postOrderTraverseVisitsThreeLevelsInChildInsertionOrder() {
        WebNode root = new WebNode("root", "Root", "root");
        WebNode firstChild = new WebNode("first", "First", "first");
        WebNode secondChild = new WebNode("second", "Second", "second");
        WebNode grandchild = new WebNode("grandchild", "Grandchild", "grandchild");
        root.addChild(firstChild);
        root.addChild(secondChild);
        firstChild.addChild(grandchild);
        WebTree tree = new WebTree(root);
        List<String> visited = new ArrayList<>();

        tree.postOrderTraverse(node -> visited.add(node.getUrl()));

        assertThat(visited).containsExactly("grandchild", "first", "second", "root");
        assertThat(tree.size()).isEqualTo(4);
    }

    @Test
    void applyScoresAggregatesThreeLevelsInPostOrder() {
        WebNode root = new WebNode("root", "Root", "root");
        WebNode child = new WebNode("child", "Child", "child");
        WebNode grandchild = new WebNode("grandchild", "Grandchild", "grandchild");
        root.addChild(child);
        child.addChild(grandchild);
        WebTree tree = new WebTree(root);
        List<String> scored = new ArrayList<>();

        tree.applyScores((title, text) -> {
            scored.add(text);
            return switch (text) {
                case "root" -> new ScoreDetail(5, Map.of("band", 1));
                case "child" -> new ScoreDetail(11, Map.of("band", 2));
                case "grandchild" -> new ScoreDetail(9, Map.of("live", 1));
                default -> throw new AssertionError("Unexpected body text: " + text);
            };
        });

        assertThat(scored).containsExactly("grandchild", "child", "root");
        assertThat(root.getSum()).isEqualTo(12.75);
        assertThat(root.getTotalHits()).containsExactlyInAnyOrderEntriesOf(
                Map.of("band", 3, "live", 1));
    }

    @Test
    void applyScoresSupportsSingleNodeAndRepeatedScoringWithoutAccumulation() {
        WebNode root = new WebNode("root", "Root", "root body");
        WebTree tree = new WebTree(root);

        tree.applyScores((title, text) -> new ScoreDetail(5, Map.of("band", 2)));
        assertThat(tree.size()).isEqualTo(1);
        assertThat(root.getSum()).isEqualTo(5);
        assertThat(root.getTotalHits()).containsExactly(Map.entry("band", 2));

        tree.applyScores((title, text) -> new ScoreDetail(3, Map.of("live", 1)));

        assertThat(root.getOwnScore()).isEqualTo(3);
        assertThat(root.getSum()).isEqualTo(3);
        assertThat(root.getOwnHits()).containsExactly(Map.entry("live", 1));
        assertThat(root.getTotalHits()).containsExactly(Map.entry("live", 1));
    }
}
