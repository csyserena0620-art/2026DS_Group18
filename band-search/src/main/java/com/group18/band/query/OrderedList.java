package com.group18.band.query;

import com.group18.band.model.Keyword;

import java.util.List;
import java.util.Map;

/**
 * 關鍵字有序串列（自行以單向鏈結串列實作）。負責人：C
 */
public final class OrderedList {

    /** 依 weight 遞減、同權重依 text 遞增插入；text 已存在則忽略。 */
    public void add(Keyword k) {
        throw new UnsupportedOperationException("TODO(C)");
    }

    public int size() {
        throw new UnsupportedOperationException("TODO(C)");
    }

    public List<Keyword> toList() {
        throw new UnsupportedOperationException("TODO(C)");
    }

    /** 例如 "演唱會 ×2 ×3 = 6\n樂團 ×3 ×1 = 3\n合計 9"。 */
    public String outputScore(Map<String, Integer> hits) {
        throw new UnsupportedOperationException("TODO(C)");
    }
}
