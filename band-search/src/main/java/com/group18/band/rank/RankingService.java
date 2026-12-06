package com.group18.band.rank;

import com.group18.band.model.RankedPage;
import com.group18.band.model.ScoreDetail;
import com.group18.band.model.ChildLink;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;

/**
 * 計分、彙總並取前 K 名根頁。負責人：D
 */
public final class RankingService {

    public List<RankedPage> rank(List<WebTree> trees, Function<String, ScoreDetail> scorer, int k) {
        RankHeap heap = new RankHeap(k);
        for (WebTree tree : trees) {
            if (tree == null) {
                continue;
            }

            tree.applyScores(scorer);
            WebNode root = tree.root();
            if (root.getSum() > 0) {
                heap.insert(root);
            }
        }

        List<RankedPage> results = new ArrayList<>();
        int rank = 1;
        for (WebNode root : heap.getTopK()) {
            List<ChildLink> topChildren = root.getChildren().stream()
                    .filter(child -> child.getSum() > 0)
                    .sorted(Comparator.comparingDouble(WebNode::getSum).reversed()
                            .thenComparing(WebNode::getUrl))
                    .limit(3)
                    .map(child -> new ChildLink(child.getUrl(), child.getTitle(), child.getSum()))
                    .toList();
            results.add(new RankedPage(
                    rank++,
                    root.getUrl(),
                    root.getTitle(),
                    root.getSum(),
                    root.getOwnScore(),
                    root.getTotalHits(),
                    topChildren));
        }
        return results;
    }
}
