package com.group18.band.rank;

import com.group18.band.crawler.UrlNormalizer;
import com.group18.band.model.ChildLink;
import com.group18.band.model.RankedPage;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 計分、彙總並取前 K 名根頁。負責人：D
 *
 * <p>總分 T(p) = B(p) + {@value WebNode#CHILD_WEIGHT} × Σ T(c)。子頁若本身也是種子（以正規化網址比對），
 * 它保留自己的排名，但分數和命中次數都不再加回母頁，避免同一頁被算兩次。
 */
public final class RankingService {

    private final double childWeight;
    private final boolean skipSeedChildren;

    /** 優化版：子頁乘 {@value WebNode#CHILD_WEIGHT}，本身是種子的子頁不加回。 */
    public RankingService() {
        this(WebNode.CHILD_WEIGHT, true);
    }

    /** 計畫書基準為 (1.0, false)。 */
    public RankingService(double childWeight, boolean skipSeedChildren) {
        this.childWeight = childWeight;
        this.skipSeedChildren = skipSeedChildren;
    }

    public List<RankedPage> rank(List<WebTree> trees, PageScorer scorer, int k) {
        if (k <= 0) {
            return List.of();
        }

        Set<String> seedUrls = new HashSet<>();
        if (skipSeedChildren) {
            for (WebTree tree : trees) {
                seedUrls.add(key(tree.root().getUrl()));
            }
        }

        RankHeap heap = new RankHeap(k);
        for (WebTree tree : trees) {
            WebNode root = tree.root();
            tree.postOrderTraverse(node ->
                    node.setCountedInParent(node == root || !seedUrls.contains(key(node.getUrl()))));
            tree.applyScores(scorer, childWeight);
            if (root.getSum() > 0) {
                heap.insert(root);
            }
        }

        List<WebNode> topRoots = heap.getTopK();
        List<RankedPage> results = new ArrayList<>(topRoots.size());
        for (int i = 0; i < topRoots.size(); i++) {
            WebNode root = topRoots.get(i);
            List<ChildLink> topChildren = root.getChildren().stream()
                    .filter(WebNode::isCountedInParent)
                    .filter(child -> child.getSum() > 0)
                    .sorted(Comparator.comparingDouble(WebNode::getSum)
                            .reversed()
                            .thenComparing(WebNode::getUrl))
                    .limit(3)
                    .map(child -> new ChildLink(child.getUrl(), child.getTitle(), child.getSum()))
                    .toList();

            results.add(new RankedPage(i + 1, root.getUrl(), root.getTitle(), root.getSum(),
                    root.getOwnScore(), root.getTotalHits(), topChildren));
        }
        return List.copyOf(results);
    }

    /** 正規化後的網址；無法正規化（例如測試用的短字串）時直接用原字串比對。 */
    private static String key(String url) {
        String normalized = UrlNormalizer.normalize(url);
        return normalized == null ? url : normalized;
    }
}
