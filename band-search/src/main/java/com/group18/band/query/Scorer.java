package com.group18.band.query;

import com.group18.band.model.Keyword;
import com.group18.band.model.ScoreDetail;

import java.util.List;

/**
 * 單頁計分 B(p) = Σ Count(p, qᵢ) × wᵢ。負責人：C
 */
public final class Scorer {

    public ScoreDetail score(String bodyText, List<Keyword> keywords) {
        throw new UnsupportedOperationException("TODO(C)");
    }
}
