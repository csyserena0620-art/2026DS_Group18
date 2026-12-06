package com.group18.band.rank;

import com.group18.band.model.CrawlResult;
import com.group18.band.model.CrawledPage;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 由爬取結果建立 WebTree。負責人：D
 */
public final class WebTreeBuilder {

    /** 依 pages 的 BFS 順序建樹；找不到父節點時掛在根節點；pages 為空回傳 null。 */
    public WebTree build(CrawlResult result) {
        List<CrawledPage> pages = result.pages();
        if (pages.isEmpty()) {
            return null;
        }

        CrawledPage rootPage = pages.get(0);
        WebNode root = toNode(rootPage);
        Map<String, WebNode> nodesByUrl = new HashMap<>();
        nodesByUrl.put(rootPage.url(), root);

        for (int i = 1; i < pages.size(); i++) {
            CrawledPage page = pages.get(i);
            WebNode node = toNode(page);
            nodesByUrl.put(page.url(), node);
            WebNode parent = nodesByUrl.get(page.parentUrl());
            if (parent == null) {
                parent = root;
            }
            parent.addChild(node);
        }

        return new WebTree(root);
    }

    private WebNode toNode(CrawledPage page) {
        return new WebNode(page.url(), page.content().title(), page.content().bodyText());
    }
}
