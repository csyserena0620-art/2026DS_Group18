package com.group18.band.logic;

import com.group18.band.model.RecommendRequest;
import com.group18.band.model.Recommendation;
import com.group18.band.recommend.DecisionTree;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * RecommendCommand 單元測試（DecisionTree 以 Mockito 假造）。負責人：A
 */
class RecommendCommandTest {

    @Test
    void returnsDecisionTreeEvaluation() {
        DecisionTree tree = mock(DecisionTree.class);
        RecommendRequest req = new RecommendRequest("live", null, null, null);
        Recommendation incomplete = new Recommendation(false, List.of("taiwanOnly"), List.of(), "", "");
        when(tree.evaluate(req)).thenReturn(incomplete);

        assertThat(new RecommendCommand(req, tree).execute()).isSameAs(incomplete);
    }
}
