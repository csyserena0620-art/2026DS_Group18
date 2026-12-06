package com.group18.band.query;

import com.group18.band.model.Keyword;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;

/**
 * 關鍵字有序串列（自行以單向鏈結串列實作）。負責人：C
 */
public final class OrderedList {

    private static final Comparator<Keyword> ORDER = Comparator.comparingInt(Keyword::weight)
            .reversed()
            .thenComparing(Keyword::text);

    private static final class Node {
        private final Keyword data;
        private Node next;

        private Node(Keyword data, Node next) {
            this.data = data;
            this.next = next;
        }
    }

    private Node head;
    private int size;

    /** 依 weight 遞減、同權重依 text 遞增插入；text 已存在則忽略。 */
    public void add(Keyword k) {
        for (Node node = head; node != null; node = node.next) {
            if (node.data.text().equals(k.text())) {
                return;
            }
        }

        Node previous = null;
        Node current = head;
        while (current != null && ORDER.compare(current.data, k) < 0) {
            previous = current;
            current = current.next;
        }
        Node inserted = new Node(k, current);
        if (previous == null) {
            head = inserted;
        } else {
            previous.next = inserted;
        }
        size++;
    }

    public int size() {
        return size;
    }

    public List<Keyword> toList() {
        List<Keyword> keywords = new ArrayList<>(size);
        for (Node node = head; node != null; node = node.next) {
            keywords.add(node.data);
        }
        return List.copyOf(keywords);
    }

    /** 例如 "演唱會 ×2 ×3 = 6\n樂團 ×3 ×1 = 3\n合計 9"。 */
    public String outputScore(Map<String, Integer> hits) {
        StringJoiner lines = new StringJoiner("\n");
        long total = 0;
        for (Node node = head; node != null; node = node.next) {
            Keyword keyword = node.data;
            int count = hits.getOrDefault(keyword.text(), 0);
            if (count > 0) {
                long subtotal = (long) count * keyword.weight();
                lines.add("%s ×%d ×%d = %d".formatted(keyword.text(), count, keyword.weight(), subtotal));
                total += subtotal;
            }
        }
        return lines.add("合計 " + total).toString();
    }
}
