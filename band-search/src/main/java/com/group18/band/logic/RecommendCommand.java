package com.group18.band.logic;

import com.group18.band.model.RecommendRequest;
import com.group18.band.model.Recommendation;
import com.group18.band.recommend.DecisionTree;

/**
 * 決策式探索推薦。負責人：A
 */
public final class RecommendCommand extends AbstractCommand<Recommendation> {

    private final RecommendRequest request;
    private final DecisionTree tree;

    public RecommendCommand(RecommendRequest request, DecisionTree tree) {
        this.request = request;
        this.tree = tree;
    }

    @Override
    public Recommendation execute() {
        throw new UnsupportedOperationException("TODO(A)");
    }
}
