package com.group18.band.rank;

import com.group18.band.model.ScoreDetail;

/**
 * 依網頁標題與正文計算單頁分數。負責人：D
 */
@FunctionalInterface
public interface PageScorer {

    ScoreDetail score(String title, String bodyText);
}
