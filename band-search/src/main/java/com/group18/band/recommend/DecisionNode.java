package com.group18.band.recommend;

import java.util.List;
import java.util.Map;

/**
 * 決策樹節點：內部節點保存問題 key 與分支，葉節點保存建議關鍵字與說明。負責人：D
 */
public final class DecisionNode {

    private final String key;
    private final Map<String, DecisionNode> branches;
    private final List<String> keywords;
    private final String explanation;

    private DecisionNode(
            String key,
            Map<String, DecisionNode> branches,
            List<String> keywords,
            String explanation) {
        this.key = key;
        this.branches = branches;
        this.keywords = keywords;
        this.explanation = explanation;
    }

    /** @param key goal 或 taiwanOnly */
    public static DecisionNode question(String key, Map<String, DecisionNode> branches) {
        return new DecisionNode(
                key,
                Map.copyOf(branches),
                List.of(),
                "");
    }

    public static DecisionNode leaf(List<String> keywords, String explanation) {
        return new DecisionNode(
                null,
                Map.of(),
                List.copyOf(keywords),
                explanation);
    }

    boolean isLeaf() {
        return key == null;
    }

    String key() {
        return key;
    }

    Map<String, DecisionNode> branches() {
        return branches;
    }

    List<String> keywords() {
        return keywords;
    }

    String explanation() {
        return explanation;
    }
}
