package com.group18.band.crawler;

import com.group18.band.model.CrawlResult;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.LongSupplier;

/**
 * 爬取結果的執行緒安全記憶體快取，超過 TTL 才重新爬。負責人：B
 *
 * <p>{@link #getOrCrawlAll} 同時爬所有種子，而且有時間上限：時間到就先回傳已經讀到的頁面，
 * 沒讀完的在背景繼續，下一次搜尋就能用到完整結果。同一個種子同時只會有一個爬取工作，大家共用。
 */
public final class CrawlService {

    /** 主頁讀不到的種子，隔這麼久就再試一次（快取時間更短時以快取時間為準）。 */
    static final Duration FAILURE_TTL = Duration.ofMinutes(5);

    private static final Duration DEFAULT_WAIT = Duration.ofSeconds(8);

    private record CachedResult(CrawlResult result, long fetchedAtNanos) {
    }

    /** 進行中的爬取；partial 是目前為止讀到的頁面。 */
    private static final class Job {
        private final CompletableFuture<Void> rootLoaded = new CompletableFuture<>();
        private final CompletableFuture<CrawlResult> done = new CompletableFuture<>();
        private volatile CrawlResult partial;

        private Job(CrawlResult partial) {
            this.partial = partial;
        }

        private void onPage(CrawlResult progress) {
            partial = progress;
            rootLoaded.complete(null);
        }

        private static Job finished(CrawlResult result) {
            Job job = new Job(result);
            job.rootLoaded.complete(null);
            job.done.complete(result);
            return job;
        }
    }

    private final Crawler crawler;
    private final long ttlNanos;
    private final long failureTtlNanos;
    private final Duration waitLimit;
    private final LongSupplier nanoTime;
    /** cache 與 running 都只在持有 lock 時存取；爬取本身不持有 lock。 */
    private final Object lock = new Object();
    private final Map<String, CachedResult> cache = new HashMap<>();
    private final Map<String, Job> running = new HashMap<>();

    public CrawlService(Crawler crawler, Duration cacheTtl) {
        this(crawler, cacheTtl, DEFAULT_WAIT);
    }

    /** @param waitLimit {@link #getOrCrawlAll} 最多等多久 */
    public CrawlService(Crawler crawler, Duration cacheTtl, Duration waitLimit) {
        this(crawler, cacheTtl, waitLimit, System::nanoTime);
    }

    CrawlService(Crawler crawler, Duration cacheTtl, LongSupplier nanoTime) {
        this(crawler, cacheTtl, DEFAULT_WAIT, nanoTime);
    }

    CrawlService(Crawler crawler, Duration cacheTtl, Duration waitLimit, LongSupplier nanoTime) {
        this.crawler = crawler;
        ttlNanos = cacheTtl.toNanos();
        failureTtlNanos = Math.min(ttlNanos, FAILURE_TTL.toNanos());
        this.waitLimit = waitLimit;
        this.nanoTime = nanoTime;
    }

    /** 取得一個種子的完整結果，需要時等到爬完。 */
    public CrawlResult getOrCrawl(String rootUrl) {
        String root = UrlNormalizer.normalize(rootUrl);
        if (root == null) {
            return crawler.crawl(rootUrl);
        }
        try {
            return lookup(root, false).done.join();
        } catch (CompletionException exception) {
            if (exception.getCause() instanceof RuntimeException cause) {
                throw cause;
            }
            throw exception;
        }
    }

    /**
     * 同時取得多個種子的結果，順序與 rootUrls 相同，最多等 waitLimit。
     *
     * <p>先等全部爬完；超過一小段時間（waitLimit 的 3/8）後，只要每個種子的主頁都讀到就先回傳。
     * 還沒讀到主頁的種子回傳沒有頁面的結果，發生非預期錯誤的也一樣，不影響其他種子。
     * 剛過期不久（不到兩倍 TTL）的結果直接先用，同時在背景更新。
     */
    public List<CrawlResult> getOrCrawlAll(List<String> rootUrls) {
        List<Job> jobs = new ArrayList<>(rootUrls.size());
        for (String rootUrl : rootUrls) {
            String root = UrlNormalizer.normalize(rootUrl);
            jobs.add(root == null ? Job.finished(crawler.crawl(rootUrl)) : lookup(root, true));
        }

        long start = System.nanoTime();
        try {
            long settled = start + waitLimit.toNanos() / 8 * 3;
            for (Job job : jobs) {
                await(job.done, settled);
            }
            long deadline = start + waitLimit.toNanos();
            for (Job job : jobs) {
                await(job.rootLoaded, deadline);
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
        return jobs.stream().map(job -> job.partial).toList();
    }

    /** 在背景開始爬，不等待；啟動時先呼叫，第一位使用者就不用等。 */
    public void preload(List<String> rootUrls) {
        for (String rootUrl : rootUrls) {
            String root = UrlNormalizer.normalize(rootUrl);
            if (root != null) {
                lookup(root, true);
            }
        }
    }

    public void clear() {
        synchronized (lock) {
            cache.clear();
            // 進行中的工作繼續跑完並交給正在等的人，但結果不會再寫進快取
            running.clear();
        }
    }

    /** 快取有效就回傳快取；否則加入進行中的工作或開始新的。allowStale 時剛過期的結果先拿來用。 */
    private Job lookup(String root, boolean allowStale) {
        synchronized (lock) {
            CachedResult cached = cache.get(root);
            long age = cached == null ? 0 : nanoTime.getAsLong() - cached.fetchedAtNanos();
            boolean hasPages = cached != null && !cached.result().pages().isEmpty();
            if (cached != null && age < (hasPages ? ttlNanos : failureTtlNanos)) {
                return Job.finished(cached.result());
            }
            Job job = running.get(root);
            if (job == null) {
                job = new Job(new CrawlResult(root, List.of(), List.of(root)));
                running.put(root, job);
                Job started = job;
                Thread.startVirtualThread(() -> run(root, started));
            }
            return allowStale && hasPages && age < 2 * ttlNanos ? Job.finished(cached.result()) : job;
        }
    }

    private void run(String root, Job job) {
        CrawlResult result = null;
        Throwable failure = null;
        try {
            result = crawler.crawl(root, job::onPage);
        } catch (RuntimeException | Error exception) {
            failure = exception;
        }
        synchronized (lock) {
            // clear() 之後才完成的舊工作不寫進快取
            if (running.remove(root, job) && result != null) {
                cache.put(root, new CachedResult(result, nanoTime.getAsLong()));
            }
        }
        if (result != null) {
            job.partial = result;
            job.done.complete(result);
        } else {
            job.done.completeExceptionally(failure);
        }
        job.rootLoaded.complete(null);
    }

    private static void await(CompletableFuture<?> future, long deadline) throws InterruptedException {
        try {
            future.get(Math.max(0, deadline - System.nanoTime()), TimeUnit.NANOSECONDS);
        } catch (TimeoutException | ExecutionException exception) {
            // 逾時或爬取出錯：用目前讀到的部分
        }
    }
}
