package com.group18.band.recommend;

import com.group18.band.model.RecommendRequest;
import com.group18.band.model.Recommendation;

/**
 * 探索推薦用的決策樹，規則見 docs/plan/01-architecture.md §6.4。負責人：E
 */
public final class DecisionTree {

    /** 高度 h = 2：goal → taiwanOnly。 */
    public static DecisionTree defaultTree() {
        throw new UnsupportedOperationException("TODO(E)");
    }

    /** O(h)；答案不足時回傳 complete=false 並列出 missing。 */
    public Recommendation evaluate(RecommendRequest ans) {
        throw new UnsupportedOperationException("TODO(E)");
    }
}
