package com.group18.band.related;

import com.group18.band.model.CrawlResult;

import java.util.List;

/**
 * 一次讀取多個外部頁面。回傳順序與 urls 相同；讀取失敗的頁面以「pages 為空」的 CrawlResult 表示，不拋例外。
 */
@FunctionalInterface
public interface PageLoader {

    List<CrawlResult> loadAll(List<String> urls);
}
