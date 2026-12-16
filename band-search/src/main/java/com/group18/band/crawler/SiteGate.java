package com.group18.band.crawler;

import java.time.Duration;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

/**
 * 一個網站的出入口：同一時間只讀一頁，讀完到下一頁之間至少隔 delay。負責人：B
 *
 * <p>多個種子在同一個網站（例如 7 個維基百科條目）時，先讓所有種子主頁讀完，才輪到子頁，
 * 這樣時間不夠時缺的是子頁，而不是整個種子。
 */
final class SiteGate {

    private final long delayNanos;
    private final ReentrantLock lock = new ReentrantLock();
    private final Condition changed = lock.newCondition();
    private boolean busy;
    private int waitingRoots;
    private boolean usedBefore;
    private long lastLeave;

    SiteGate(long delayNanos) {
        this.delayNanos = delayNanos;
    }

    /** 等到輪到自己並滿足間隔；成功返回後一定要呼叫 {@link #leave()}。 */
    void enter(boolean root) throws InterruptedException {
        long wait;
        lock.lockInterruptibly();
        try {
            if (root) {
                waitingRoots++;
            }
            try {
                while (busy || (!root && waitingRoots > 0)) {
                    changed.await();
                }
                busy = true;
            } finally {
                if (root) {
                    waitingRoots--;
                    changed.signalAll();
                }
            }
            wait = usedBefore ? delayNanos - (System.nanoTime() - lastLeave) : 0;
        } finally {
            lock.unlock();
        }
        if (wait > 0) {
            try {
                Thread.sleep(Duration.ofNanos(wait));
            } catch (InterruptedException exception) {
                release(false);
                throw exception;
            }
        }
    }

    void leave() {
        release(true);
    }

    private void release(boolean fetched) {
        lock.lock();
        try {
            busy = false;
            if (fetched) {
                usedBefore = true;
                lastLeave = System.nanoTime();
            }
            changed.signalAll();
        } finally {
            lock.unlock();
        }
    }
}
