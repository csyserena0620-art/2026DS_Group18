package com.group18.band.recommend;

import java.util.List;
import java.util.Map;

/**
 * 決策樹節點：內部節點保存問題 key 與分支，葉節點保存建議關鍵字與說明。負責人：D
 */
public final class DecisionNode {

    private DecisionNode() {
    }

    /** @param key goal 或 taiwanOnly */
    public static DecisionNode question(String key, Map<String, DecisionNode> branches) {
        throw new UnsupportedOperationException("TODO(D)");
    }

    public static DecisionNode leaf(List<String> keywords, String explanation) {
        throw new UnsupportedOperationException("TODO(D)");
    }
}
