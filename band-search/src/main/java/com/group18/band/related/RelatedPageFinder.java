package com.group18.band.related;

import com.group18.band.rank.WebTree;

import java.util.List;

/**
 * 使用者的關鍵字在種子網站中完全沒命中時，到外部搜尋「關鍵字＋主題詞」，找出與查詢相關的音樂或演藝頁面。
 *
 * <p>例如搜尋「寶可夢」→ 找到「寶可夢動畫音樂列表」等頁面。回傳的每一頁都是一棵只有根節點的 WebTree，
 * 由 SearchBandCommand 負責計分，並過濾掉與查詢或主題無關的頁面。
 */
@FunctionalInterface
public interface RelatedPageFinder {

    /** 不啟用時使用：永遠回傳空清單。 */
    RelatedPageFinder NONE = (terms, topic) -> List.of();

    /**
     * @param terms 要搜尋的關鍵字（已正規化），不會是空清單
     * @param topic 要找哪一類內容
     * @return 找到的頁面；找不到或外部服務失敗時回傳空清單，不拋例外
     */
    List<WebTree> find(List<String> terms, Topic topic);
}
