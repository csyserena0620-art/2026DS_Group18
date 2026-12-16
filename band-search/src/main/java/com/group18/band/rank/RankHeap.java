package com.group18.band.rank;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

/**
 * 容量為 K 的 Min-Heap（內部使用 java.util.PriorityQueue），堆頂為目前保留項目中最差的一筆。負責人：D
 *
 * <p>從 R 個候選取前 K 名為 O(R log K)，不必全部排序。
 *
 * @param <T> 排名的對象：根頁節點（{@link #forNodes}），或依意圖調整過分數的結果（IntentRanker）
 */
public final class RankHeap<T> {

    private final int capacity;
    private final Comparator<? super T> worstFirst;
    private final PriorityQueue<T> heap;

    /** @param bestFirst 名次在前的排前面；不同的項目不應該比出相等，否則先後不固定 */
    public RankHeap(int k, Comparator<? super T> bestFirst) {
        capacity = Math.max(0, k);
        worstFirst = bestFirst.reversed();
        heap = new PriorityQueue<>(worstFirst);
    }

    /** 以總分排名的根頁節點：總分遞減，同分時 url 字典序遞增。 */
    public static RankHeap<WebNode> forNodes(int k) {
        return new RankHeap<>(k, Comparator.comparingDouble(WebNode::getSum).reversed()
                .thenComparing(WebNode::getUrl));
    }

    /** k ≤ 0 時不保留；未滿直接加入；已滿且優於堆頂才替換。 */
    public void insert(T item) {
        if (capacity == 0) {
            return;
        }
        if (heap.size() < capacity) {
            heap.offer(item);
        } else if (worstFirst.compare(item, heap.peek()) > 0) {
            heap.poll();
            heap.offer(item);
        }
    }

    /** 名次由前到後；呼叫後 heap 清空。 */
    public List<T> getTopK() {
        List<T> result = new ArrayList<>(heap.size());
        while (!heap.isEmpty()) {
            result.add(heap.poll());
        }
        Collections.reverse(result);
        return result;
    }
}
