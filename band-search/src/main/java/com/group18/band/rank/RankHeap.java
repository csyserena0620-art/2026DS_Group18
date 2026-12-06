package com.group18.band.rank;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

/**
 * 容量為 K 的 Min-Heap（內部使用 java.util.PriorityQueue），堆頂為目前保留項目中最差的一筆。負責人：D
 */
public final class RankHeap {

    private static final Comparator<WebNode> WORST_FIRST =
            Comparator.comparingDouble(WebNode::getSum)
                    .thenComparing(WebNode::getUrl, Comparator.reverseOrder());

    private final int capacity;
    private final PriorityQueue<WebNode> heap;

    public RankHeap(int k) {
        capacity = Math.max(0, k);
        heap = new PriorityQueue<>(WORST_FIRST);
    }

    /** k ≤ 0 時不保留；未滿直接加入；已滿且優於堆頂才替換。 */
    public void insert(WebNode node) {
        if (capacity == 0) {
            return;
        }
        if (heap.size() < capacity) {
            heap.offer(node);
        } else if (WORST_FIRST.compare(node, heap.peek()) > 0) {
            heap.poll();
            heap.offer(node);
        }
    }

    /** 總分遞減，同分時 url 字典序遞增；呼叫後 heap 清空。 */
    public List<WebNode> getTopK() {
        List<WebNode> result = new ArrayList<>(heap.size());
        while (!heap.isEmpty()) {
            result.add(heap.poll());
        }
        Collections.reverse(result);
        return result;
    }
}
