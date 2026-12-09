package com.group18.band.crawler;

import com.group18.band.model.CrawlResult;
import com.group18.band.model.CrawledPage;
import com.group18.band.model.PageContent;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * 以 CrawlQueue 進行 BFS 爬取。負責人：B
 */
public final class Crawler {

    private record Discovery(String parentUrl, int depth) {
    }

    private final HTMLHandler handler;
    private final CrawlConfig config;
    private final long delayNanos;
    private boolean fetchedBefore;
    private long lastFetchEnd;

    public Crawler(HTMLHandler handler, CrawlConfig config) {
        this.handler = handler;
        this.config = config;
        delayNanos = TimeUnit.MILLISECONDS.toNanos(Math.max(0, config.delayMs()));
    }

    public CrawlResult crawl(String rootUrl) {
        String root = UrlNormalizer.normalize(rootUrl);
        if (root == null) {
            List<String> failures = rootUrl == null ? List.of() : List.of(rootUrl);
            return new CrawlResult(null, List.of(), failures);
        }

        CrawlQueue queue = new CrawlQueue();
        // Map 的鍵是已發現的網址，值保留第一次發現時的父頁與深度。
        Map<String, Discovery> visited = new HashMap<>();
        List<CrawledPage> pages = new ArrayList<>();
        List<String> failedUrls = new ArrayList<>();
        String rootHost = UrlNormalizer.host(root);

        visited.put(root, new Discovery(null, 0));
        queue.enqueue(root);
        while (!queue.isEmpty() && pages.size() < config.maxPagesPerRoot()) {
            String url = queue.dequeue();
            Discovery discovery = visited.get(url);
            String html;
            try {
                html = fetch(url);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                failedUrls.add(url);
                break;
            } catch (FetchException exception) {
                failedUrls.add(url);
                if (Thread.currentThread().isInterrupted()) {
                    break;
                }
                continue;
            }

            PageContent page = handler.parseTags(url, html);
            pages.add(new CrawledPage(url, discovery.parentUrl(), discovery.depth(), page));
            if (discovery.depth() < config.maxDepth() && pages.size() < config.maxPagesPerRoot()) {
                Discovery child = new Discovery(url, discovery.depth() + 1);
                for (String link : handler.getSubLinks(page, rootHost, config.sameHostOnly())) {
                    if (visited.putIfAbsent(link, child) == null) {
                        queue.enqueue(link);
                    }
                }
            }
        }
        return new CrawlResult(root, List.copyOf(pages), List.copyOf(failedUrls));
    }

    private synchronized String fetch(String url) throws FetchException, InterruptedException {
        if (Thread.currentThread().isInterrupted()) {
            throw new InterruptedException("爬取已中斷");
        }
        if (fetchedBefore) {
            long remaining = delayNanos - (System.nanoTime() - lastFetchEnd);
            if (remaining > 0) {
                Thread.sleep(Duration.ofNanos(remaining));
            }
        }
        try {
            return handler.getHTML(url);
        } finally {
            fetchedBefore = true;
            lastFetchEnd = System.nanoTime();
        }
    }
}
