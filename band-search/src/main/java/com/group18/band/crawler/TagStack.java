package com.group18.band.crawler;

/**
 * 管理 HTML 標籤的堆疊（自行實作，不可使用 java.util.Stack／ArrayDeque）。負責人：B
 */
public final class TagStack {

    public void push(String tag) {
        throw new UnsupportedOperationException("TODO(B)");
    }

    public String pop() {
        throw new UnsupportedOperationException("TODO(B)");
    }

    public String peek() {
        throw new UnsupportedOperationException("TODO(B)");
    }

    public boolean isEmpty() {
        throw new UnsupportedOperationException("TODO(B)");
    }

    public int size() {
        throw new UnsupportedOperationException("TODO(B)");
    }

    /** 檢查原始 HTML 的開始／結束標籤是否成對（忽略 void 元素、註解、DOCTYPE）。 */
    public static boolean isValid(String rawHtml) {
        throw new UnsupportedOperationException("TODO(B)");
    }
}
