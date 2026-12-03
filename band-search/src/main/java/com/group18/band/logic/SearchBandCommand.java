package com.group18.band.logic;

import com.group18.band.model.SearchResult;

/**
 * 階層加權搜尋：解析查詢 → 爬取（快取）→ 建樹 → 後序計分 → RankHeap 取前 K 名。負責人：A
 *
 * <p>TODO(A) 任務 2：建構子加入 QueryParser、CrawlService、WebTreeBuilder、RankingService、Scorer 與種子清單。
 */
public final class SearchBandCommand extends AbstractCommand<SearchResult> {

    private final String query;
    private final int k;

    public SearchBandCommand(String query, int k) {
        this.query = query;
        this.k = k;
    }

    @Override
    public SearchResult execute() {
        throw new UnsupportedOperationException("TODO(A)");
    }
}
