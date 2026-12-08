package com.group18.band.crawler;

import org.jsoup.nodes.Node;

import java.util.Arrays;
import java.util.Locale;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 管理 HTML 標籤的堆疊（自行實作，不可使用 java.util.Stack／ArrayDeque）。負責人：B
 */
public final class TagStack {

    private static final Set<String> VOID_TAGS = Set.of(
            "area", "base", "br", "col", "embed", "hr", "img", "input", "link", "meta",
            "source", "track", "wbr");
    private static final Set<String> RAW_TEXT_TAGS = Set.of("script", "style", "textarea", "title");
    private static final String ATTRIBUTES = "(?:\"[^\"]*\"|'[^']*'|[^<>\"'])*+";
    private static final Pattern TAG = Pattern.compile(
            "<!--(?s:.*?)-->|<!doctype\\b" + ATTRIBUTES + ">|<(/?)([a-z][a-z0-9:_-]*)"
                    + ATTRIBUTES + ">",
            Pattern.CASE_INSENSITIVE);

    private Object[] entries = new Object[16];
    private int size;

    public void push(String tag) {
        pushEntry(tag);
    }

    public String pop() {
        return (String) popEntry();
    }

    public String peek() {
        return (String) peekEntry();
    }

    // DOM 走訪使用同一份堆疊實作保存 jsoup 節點。
    void pushNode(Node node) {
        pushEntry(node);
    }

    Node popNode() {
        return (Node) popEntry();
    }

    private void pushEntry(Object entry) {
        if (size == entries.length) {
            entries = Arrays.copyOf(entries, entries.length * 2);
        }
        entries[size++] = entry;
    }

    private Object popEntry() {
        Object entry = peekEntry();
        entries[--size] = null;
        return entry;
    }

    private Object peekEntry() {
        if (isEmpty()) {
            throw new NoSuchElementException("堆疊為空");
        }
        return entries[size - 1];
    }

    public boolean isEmpty() {
        return size == 0;
    }

    public int size() {
        return size;
    }

    /** 檢查原始 HTML 的開始／結束標籤是否成對（忽略 void 元素、註解、DOCTYPE）。 */
    public static boolean isValid(String rawHtml) {
        if (rawHtml == null) {
            return false;
        }
        TagStack stack = new TagStack();
        Matcher tags = TAG.matcher(rawHtml);
        int position = 0;
        while (tags.find(position)) {
            position = tags.end();
            if (tags.group(2) == null) {
                continue;
            }
            String tag = tags.group(2).toLowerCase(Locale.ROOT);
            if (VOID_TAGS.contains(tag) || tags.group().endsWith("/>")) {
                continue;
            }
            if (tags.group(1).equals("/")) {
                if (stack.isEmpty() || !stack.pop().equals(tag)) {
                    return false;
                }
            } else if (RAW_TEXT_TAGS.contains(tag)) {
                Matcher end = Pattern.compile("</" + tag + "\\s*>", Pattern.CASE_INSENSITIVE).matcher(rawHtml);
                if (!end.find(position)) {
                    return false;
                }
                position = end.end();
            } else {
                stack.push(tag);
            }
        }
        return stack.isEmpty();
    }
}
