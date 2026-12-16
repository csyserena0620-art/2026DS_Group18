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
 * <p>總分 T(p) = B(p) + {@value WebNode#CHILD_WEIGHT} × 子頁貢獻。子頁貢獻有上限，
 * 見 {@link WebNode#calculateSum(double, boolean)}。子頁若本身也是種子（同一頁的不同網址寫法也算，
 * 例如維基百科的 /wiki/ 與 /zh-tw/），它保留自己的排名，但分數和命中次數都不再加回母頁，避免同一頁被算兩次。
 */
public final class RankingService {

    private final double childWeight;
    private final boolean skipSeedChildren;
    private final boolean capChildren;

    /** 優化版：子頁乘 {@value WebNode#CHILD_WEIGHT}且有上限，本身是種子的子頁不加回。 */
    public RankingService() {
        this(WebNode.CHILD_WEIGHT, true, true);
    }

    /** 計畫書基準為 (1.0, false, false)。 */
    public RankingService(double childWeight, boolean skipSeedChildren, boolean capChildren) {
        this.childWeight = childWeight;
        this.skipSeedChildren = skipSeedChildren;
        this.capChildren = capChildren;
    }

    /** 計分後以容量 K 的 {@link RankHeap} 取前 K 名。 */
    public List<RankedPage> rank(List<WebTree> trees, PageScorer scorer, int k) {
        if (k <= 0) {
            return List.of();
        }

        RankHeap<WebNode> heap = RankHeap.forNodes(k);
        scoreRoots(trees, scorer).forEach(heap::insert);
        List<WebNode> topRoots = heap.getTopK();
        List<RankedPage> results = new ArrayList<>(topRoots.size());
        for (WebNode root : topRoots) {
            results.add(toPage(results.size() + 1, root));
        }
        return List.copyOf(results);
    }

    /**
     * 只計分、不排名：所有有命中的根頁，依 trees 的順序，rank 一律為 0。
     * 給還要再調整分數的呼叫端使用（依意圖調整後名次會變，所以等調整完才取前 K 名）。
     */
    public List<RankedPage> score(List<WebTree> trees, PageScorer scorer) {
        return scoreRoots(trees, scorer).stream().map(root -> toPage(0, root)).toList();
    }

    /** 每棵樹後序計分，回傳總分大於 0 的根頁。 */
    private List<WebNode> scoreRoots(List<WebTree> trees, PageScorer scorer) {
        Set<String> seedUrls = new HashSet<>();
        if (skipSeedChildren) {
            for (WebTree tree : trees) {
                seedUrls.add(key(tree.root().getUrl()));
            }
        }

        List<WebNode> roots = new ArrayList<>(trees.size());
        for (WebTree tree : trees) {
            WebNode root = tree.root();
            tree.postOrderTraverse(node ->
                    node.setCountedInParent(node == root || !seedUrls.contains(key(node.getUrl()))));
            tree.applyScores(scorer, childWeight, capChildren);
            if (root.getSum() > 0) {
                roots.add(root);
            }
        }

        return roots;
    }

    private static RankedPage toPage(int rank, WebNode root) {
        List<ChildLink> topChildren = root.getChildren().stream()
                .filter(WebNode::isCountedInParent)
                .filter(child -> child.getSum() > 0)
                .sorted(Comparator.comparingDouble(WebNode::getSum)
                        .reversed()
                        .thenComparing(WebNode::getUrl))
                .limit(3)
                .map(child -> new ChildLink(child.getUrl(), child.getTitle(), child.getSum()))
                .toList();
        return new RankedPage(rank, root.getUrl(), root.getTitle(), root.getSum(),
                root.getOwnScore(), root.getTotalHits(), topChildren);
    }

    /** 用來比對是否同一頁的網址；無法正規化（例如測試用的短字串）時直接用原字串比對。 */
    private static String key(String url) {
        String normalized = UrlNormalizer.normalize(url);
        return normalized == null ? url : UrlNormalizer.samePageKey(normalized);
    }
}
