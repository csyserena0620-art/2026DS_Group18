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

        // 子頁合計 20 最多算到自身的 5 分，但不低於最高分子頁 11：5 + 0.5 × 11
        assertThat(root.getSum()).isEqualTo(10.5);
        assertThat(root.getTotalHits()).containsExactlyInAnyOrderEntriesOf(
                Map.of("band", 6, "live", 1));

        // 計畫書第 12 頁的例子：子頁全數加回，5 + 11 + 9 = 25
        root.calculateSum(1.0, false);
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
    void manyHighScoringChildrenCannotLiftAPageThatBarelyMentionsTheKeyword() {
        WebNode portal = scoredParent(3, 9, 9, 9, 9, 9, 9, 9, 9);

        // 本人的頁面 16 分：沒有上限時入口網站 3 + 0.5 × 72 = 39 會贏；有上限時只算最高分子頁，3 + 0.5 × 9 = 7.5
        portal.calculateSum(0.5, false);
        assertThat(portal.getSum()).isEqualTo(39);
        portal.calculateSum();
        assertThat(portal.getSum()).isEqualTo(7.5).isLessThan(scoredParent(16).getSum());
    }

    @Test
    void pageWithoutKeywordStillCountsItsBestChild() {
        // 首頁 0 分：算最高分的子頁，而不是整個網站消失
        assertThat(scoredParent(0, 8, 6).getSum()).isEqualTo(4);
        // 首頁多 1 分時不能反而變低
        assertThat(scoredParent(1, 8, 6).getSum()).isEqualTo(5);
        // 子頁合計比自身低時，上限沒有作用
        assertThat(scoredParent(10, 4, 2).getSum()).isEqualTo(13);
        assertThat(scoredParent(7).getSum()).isEqualTo(7);
        // 合計超過自身時只算到自身的分數：10 + 0.5 × min(8 + 7, 10)
        assertThat(scoredParent(10, 8, 7).getSum()).isEqualTo(15);
    }

    private static WebNode scoredParent(double own, double... children) {
        WebNode parent = new WebNode("parent", "", "");
        parent.setOwnScore(new ScoreDetail(own, Map.of()));
        for (double score : children) {
            WebNode child = new WebNode("child", "", "");
            child.setOwnScore(new ScoreDetail(score, Map.of()));
            child.calculateSum();
            parent.addChild(child);
        }
        parent.calculateSum();
        return parent;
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
