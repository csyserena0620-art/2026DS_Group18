package com.group18.band.crawler;

import java.util.NoSuchElementException;

/**
 * 待爬取網址的先進先出佇列（自行以鏈結串列實作）。負責人：B
 */
public final class CrawlQueue {

    private static final class Entry {
        private final String url;
        private Entry next;

        private Entry(String url) {
            this.url = url;
        }
    }

    private Entry head;
    private Entry tail;
    private int size;

    public void enqueue(String url) {
        Entry entry = new Entry(url);
        if (tail == null) {
            head = entry;
        } else {
            tail.next = entry;
        }
        tail = entry;
        size++;
    }

    /** @throws NoSuchElementException 佇列為空時 */
    public String dequeue() {
        if (head == null) {
            throw new NoSuchElementException("佇列為空");
        }
        String url = head.url;
        head = head.next;
        if (head == null) {
            tail = null;
        }
        size--;
        return url;
    }

    public boolean isEmpty() {
        return size == 0;
    }

    public int size() {
        return size;
    }
}
