package com.group18.band.rank;

import com.group18.band.model.RankedPage;
import com.group18.band.model.ScoreDetail;

import java.util.List;
import java.util.function.Function;

/**
 * 計分、彙總並取前 K 名根頁。負責人：D
 */
public final class RankingService {

    public List<RankedPage> rank(List<WebTree> trees, Function<String, ScoreDetail> scorer, int k) {
        throw new UnsupportedOperationException("TODO(D)");
    }
}
