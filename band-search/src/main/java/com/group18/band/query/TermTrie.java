package com.group18.band.query;

import java.util.HashMap;
import java.util.Map;

/**
 * 字典樹（自行實作）：存放已知的詞，用來從某個位置找出最長的已知詞。負責人：C
 *
 * <p>每條邊是一個字，從根走到標記為結尾的節點就是一個詞；開頭相同的詞（草東、草東沒有派對）共用節點。
 * 插入與查詢都只和詞的長度 L 有關，為 O(L)，和字典裡有多少詞無關。
 */
final class TermTrie {

    private static final class Node {
        private final Map<Character, Node> children = new HashMap<>();
        private boolean end;
    }

    private final Node root = new Node();

    /** 加入一個已正規化的詞；空字串忽略。 */
    void add(String term) {
        if (term.isEmpty()) {
            return;
        }
        Node node = root;
        for (int i = 0; i < term.length(); i++) {
            node = node.children.computeIfAbsent(term.charAt(i), c -> new Node());
        }
        node.end = true;
    }

    /**
     * 從 text[from] 開始的最長已知詞的結尾位置（不含）；沒有時回傳 -1。
     * 英數字要是完整單字，「mayday」不會從「maydays」裡切出來。
     */
    int longestMatch(String text, int from) {
        int longest = -1;
        Node node = root;
        for (int i = from; i < text.length(); i++) {
            node = node.children.get(text.charAt(i));
            if (node == null) {
                break;
            }
            if (node.end && KeywordCounter.onWordBoundary(text, from, i + 1)) {
                longest = i + 1;
            }
        }
        return longest;
    }

    boolean contains(String term) {
        return !term.isEmpty() && longestMatch(term, 0) == term.length();
    }
}
