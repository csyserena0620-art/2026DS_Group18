package com.group18.band.rank;

import com.group18.band.model.ScoreDetail;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class WebNodeTest {

    @Test
    void calculateSumCombinesOwnAndChildScoresAndHits() {
        WebNode root = new WebNode("root", "Root", "");
        WebNode firstChild = new WebNode("first", "First", "");
        WebNode secondChild = new WebNode("second", "Second", "");
        root.addChild(firstChild);
        root.addChild(secondChild);

        root.setOwnScore(new ScoreDetail(5, Map.of("band", 1)));
        firstChild.setOwnScore(new ScoreDetail(11, Map.of("band", 2, "live", 1)));
        secondChild.setOwnScore(new ScoreDetail(9, Map.of("band", 3)));
        firstChild.calculateSum();
        secondChild.calculateSum();
        root.calculateSum();

        assertThat(root.getSum()).isEqualTo(15);
        assertThat(root.getTotalHits()).containsExactlyInAnyOrderEntriesOf(
                Map.of("band", 6, "live", 1));

        // 計畫書第 12 頁的例子：子頁全數加回，5 + 11 + 9 = 25
        root.calculateSum(1.0);
        assertThat(root.getSum()).isEqualTo(25);
    }

    @Test
    void calculateSumOverwritesPreviousTotals() {
        WebNode root = new WebNode("root", "Root", "");
        WebNode child = new WebNode("child", "Child", "");
        root.addChild(child);

        root.setOwnScore(new ScoreDetail(5, Map.of("band", 1)));
        child.setOwnScore(new ScoreDetail(11, Map.of("band", 2)));
        child.calculateSum();
        root.calculateSum();

        root.setOwnScore(new ScoreDetail(2, Map.of("live", 1)));
        child.setOwnScore(new ScoreDetail(3, Map.of("live", 4)));
        child.calculateSum();
        root.calculateSum();

        assertThat(root.getSum()).isEqualTo(3.5);
        assertThat(root.getOwnHits()).containsExactly(Map.entry("live", 1));
        assertThat(root.getTotalHits()).containsExactly(Map.entry("live", 5));
    }

    @Test
    void childNotCountedInParentAddsNeitherScoreNorHits() {
        WebNode root = new WebNode("root", "Root", "");
        WebNode counted = new WebNode("counted", "Counted", "");
        WebNode seed = new WebNode("seed", "Seed", "");
        root.addChild(counted);
        root.addChild(seed);
        seed.setCountedInParent(false);

        root.setOwnScore(new ScoreDetail(4, Map.of("band", 1)));
        counted.setOwnScore(new ScoreDetail(6, Map.of("band", 2)));
        seed.setOwnScore(new ScoreDetail(100, Map.of("band", 50)));
        counted.calculateSum();
        seed.calculateSum();
        root.calculateSum();

        assertThat(root.getSum()).isEqualTo(4 + 0.5 * 6);
        assertThat(root.getTotalHits()).containsExactly(Map.entry("band", 3));
        assertThat(seed.getSum()).isEqualTo(100);
    }

    @Test
    void addChildPreservesInsertionOrderAndGettersExposeNodeData() {
        WebNode parent = new WebNode("parent", "Parent", "parent body");
        WebNode first = new WebNode("first", "First", "first body");
        WebNode second = new WebNode("second", "Second", "second body");
        parent.addChild(first);
        parent.addChild(second);

        assertThat(parent.getUrl()).isEqualTo("parent");
        assertThat(parent.getTitle()).isEqualTo("Parent");
        assertThat(parent.getBodyText()).isEqualTo("parent body");
        assertThat(parent.getChildren()).containsExactly(first, second);
    }
}
