package com.group18.band.crawler;

import org.junit.jupiter.api.Test;

import java.util.NoSuchElementException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CrawlQueueTest {

    @Test
    void emptyQueueThrowsAndCanBeReused() {
        CrawlQueue queue = new CrawlQueue();
        assertTrue(queue.isEmpty());
        assertThrows(NoSuchElementException.class, queue::dequeue);

        queue.enqueue("a");
        assertEquals("a", queue.dequeue());
        assertTrue(queue.isEmpty());
        assertEquals(0, queue.size());

        queue.enqueue("b");
        assertEquals("b", queue.dequeue());
    }

    @Test
    void preservesFifoWhenAddingAndRemoving() {
        CrawlQueue queue = new CrawlQueue();
        queue.enqueue("a");
        queue.enqueue("b");
        assertEquals("a", queue.dequeue());
        queue.enqueue("c");
        assertEquals(2, queue.size());
        assertEquals("b", queue.dequeue());
        assertEquals("c", queue.dequeue());
    }

    @Test
    void storesTenThousandUrlsInOrder() {
        CrawlQueue queue = new CrawlQueue();
        for (int index = 0; index < 10_000; index++) {
            queue.enqueue("https://example.org/" + index);
        }
        assertEquals(10_000, queue.size());
        for (int index = 0; index < 10_000; index++) {
            assertEquals("https://example.org/" + index, queue.dequeue());
        }
        assertTrue(queue.isEmpty());
    }
}
