package com.group18.band.crawler;

import com.group18.band.model.CrawlResult;
import com.group18.band.model.CrawledPage;
import com.group18.band.model.PageContent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * 以 CrawlQueue 進行 BFS 爬取。負責人：B
 *
 * <p>可由多個執行緒同時爬不同的種子：不同網站同時進行，同一網站一次一頁並保持間隔（{@link SiteGate}）。
 */
public final class Crawler {

    private record Discovery(String parentUrl, int depth) {
    }

    private final HTMLHandler handler;
    private final CrawlConfig config;
    private final long delayNanos;
    private final Map<String, SiteGate> gates = new ConcurrentHashMap<>();

    /** 連續失敗這麼多頁就停止：網站多半在拒絕爬蟲（例如拓元活動頁一律回 401），再試只是增加對方負擔。 */
    static final int MAX_CONSECUTIVE_FAILURES = 5;

    public Crawler(HTMLHandler handler, CrawlConfig config) {
        this.handler = handler;
        this.config = config;
        delayNanos = TimeUnit.MILLISECONDS.toNanos(Math.max(0, config.delayMs()));
    }

    public CrawlResult crawl(String rootUrl) {
        return crawl(rootUrl, progress -> { });
    }

    /** 同 {@link #crawl(String)}，並在每讀完一頁時把目前為止的結果交給 onPage。 */
    CrawlResult crawl(String rootUrl, Consumer<CrawlResult> onPage) {
        String root = UrlNormalizer.normalize(rootUrl);
        if (root == null) {
            List<String> failures = rootUrl == null ? List.of() : List.of(rootUrl);
            return new CrawlResult(null, List.of(), failures);
        }

        CrawlQueue queue = new CrawlQueue();
        // Map 的鍵是已發現的網址，值保留第一次發現時的父頁與深度。
        Map<String, Discovery> visited = new HashMap<>();
        // 同一頁的不同網址（維基百科的語言變體、追蹤參數）只讀一次。
        Set<String> seenPages = new HashSet<>();
        List<CrawledPage> pages = new ArrayList<>();
        List<String> failedUrls = new ArrayList<>();
        String rootHost = UrlNormalizer.host(root);

        // 已讀過的頁面：網址與它宣告的正式網址 → 標題
        Map<String, String> readPages = new HashMap<>();
        int consecutiveFailures = 0;
        visited.put(root, new Discovery(null, 0));
        seenPages.add(UrlNormalizer.samePageKey(root));
        queue.enqueue(root);
        while (!queue.isEmpty() && pages.size() < config.maxPagesPerRoot()
                && consecutiveFailures < MAX_CONSECUTIVE_FAILURES) {
            String url = queue.dequeue();
            if (readPages.containsKey(UrlNormalizer.samePageKey(url))) {
                continue;
            }
            Discovery discovery = visited.get(url);
            String html;
            try {
                html = fetch(url, discovery.depth() == 0);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                failedUrls.add(url);
                break;
            } catch (FetchException exception) {
                failedUrls.add(url);
                if (Thread.currentThread().isInterrupted()) {
                    break;
                }
                consecutiveFailures++;
                continue;
            }

            consecutiveFailures = 0;
            PageContent page = handler.parseTags(url, html);
            String canonical = HTMLHandler.canonicalUrl(url, html);
            if (isDuplicate(canonical, page.title(), readPages)) {
                continue;
            }
            readPages.put(UrlNormalizer.samePageKey(url), page.title());
            if (canonical != null && !isHomePage(canonical)) {
                readPages.put(UrlNormalizer.samePageKey(canonical), page.title());
            }
            pages.add(new CrawledPage(url, discovery.parentUrl(), discovery.depth(), page));
            onPage.accept(new CrawlResult(root, List.copyOf(pages), List.copyOf(failedUrls)));
            if (discovery.depth() < config.maxDepth() && pages.size() < config.maxPagesPerRoot()) {
                Discovery child = new Discovery(url, discovery.depth() + 1);
                for (String link : handler.getSubLinks(page, rootHost, config.sameHostOnly())) {
                    if (seenPages.add(UrlNormalizer.samePageKey(link))) {
                        visited.put(link, child);
                        queue.enqueue(link);
                    }
                }
            }
        }
        return new CrawlResult(root, List.copyOf(pages), List.copyOf(failedUrls));
    }

    /**
     * 這一頁其實是已讀過的頁面，例如維基百科「滅火器」重新導向到種子「滅火器樂團」，重複計入會讓它的分數多算。
     * 有些網站每一頁的正式網址都寫成首頁，所以指到首頁時還要標題相同才算。
     */
    private static boolean isDuplicate(String canonical, String title, Map<String, String> readPages) {
        if (canonical == null) {
            return false;
        }
        String readTitle = readPages.get(UrlNormalizer.samePageKey(canonical));
        return readTitle != null
                && (!isHomePage(canonical) || readTitle.equals(title));
    }

    private static boolean isHomePage(String normalizedUrl) {
        return UrlNormalizer.httpUri(normalizedUrl).getPath().equals("/");
    }

    private String fetch(String url, boolean root) throws FetchException, InterruptedException {
        if (Thread.currentThread().isInterrupted()) {
            throw new InterruptedException("爬取已中斷");
        }
        SiteGate gate = gates.computeIfAbsent(UrlNormalizer.site(url), site -> new SiteGate(delayNanos));
        gate.enter(root);
        try {
            return handler.getHTML(url);
        } finally {
            gate.leave();
        }
    }
}
