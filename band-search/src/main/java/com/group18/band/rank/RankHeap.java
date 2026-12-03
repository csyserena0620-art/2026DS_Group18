package com.group18.band.rank;

import java.util.List;

/**
 * 容量為 K 的 Min-Heap（內部使用 java.util.PriorityQueue），堆頂為目前保留項目中最差的一筆。負責人：D
 */
public final class RankHeap {

    public RankHeap(int k) {
        // TODO(D)
    }

    /** k ≤ 0 時不保留；未滿直接加入；已滿且優於堆頂才替換。 */
    public void insert(WebNode node) {
        throw new UnsupportedOperationException("TODO(D)");
    }

    /** 總分遞減，同分時 url 字典序遞增；呼叫後 heap 清空。 */
    public List<WebNode> getTopK() {
        throw new UnsupportedOperationException("TODO(D)");
    }
}
