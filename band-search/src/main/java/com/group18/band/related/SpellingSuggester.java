package com.group18.band.related;

import java.util.Optional;

/**
 * 外部服務（例如維基百科搜尋）給的拼字建議。負責人：C
 *
 * <p>只在自己的字典給不出建議時才呼叫，避免每次查詢都多一個網路請求。連線失敗時回傳空值，不影響搜尋。
 */
public interface SpellingSuggester {

    /** 不提供建議（關閉外部拼字建議時使用）。 */
    SpellingSuggester NONE = query -> Optional.empty();

    /**
     * @param query 正規化後的查詢，例如「茄子旦 演唱會」
     * @return 建議的拼法；沒有建議或連線失敗時為空值
     */
    Optional<String> suggest(String query);
}
