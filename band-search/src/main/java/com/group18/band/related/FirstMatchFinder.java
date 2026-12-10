package com.group18.band.related;

import com.group18.band.rank.WebTree;

import java.util.List;

/**
 * 依序嘗試多個 RelatedPageFinder，回傳第一個找到頁面的結果。
 * 例如設定了 Tavily key 時先用 Tavily，沒有結果或失敗再改用維基百科。
 */
public final class FirstMatchFinder implements RelatedPageFinder {

    private final List<RelatedPageFinder> finders;

    public FirstMatchFinder(List<RelatedPageFinder> finders) {
        this.finders = List.copyOf(finders);
    }

    @Override
    public List<WebTree> find(List<String> terms, Topic topic) {
        for (RelatedPageFinder finder : finders) {
            List<WebTree> trees;
            try {
                trees = finder.find(terms, topic);
            } catch (RuntimeException e) {
                continue;
            }
            if (!trees.isEmpty()) {
                return trees;
            }
        }
        return List.of();
    }
}
