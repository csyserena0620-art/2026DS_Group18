package com.group18.band.rank;

import com.group18.band.model.ChildLink;
import com.group18.band.model.RankedPage;
import com.group18.band.model.ScoreDetail;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;

/**
 * 計分、彙總並取前 K 名根頁。負責人：D
 */
public final class RankingService {

    public List<RankedPage> rank(List<WebTree> trees, Function<String, ScoreDetail> scorer, int k) {
        if (k <= 0) {
            return List.of();
        }

        RankHeap heap = new RankHeap(k);
        for (WebTree tree : trees) {
            tree.applyScores(scorer);
            WebNode root = tree.root();
            if (root.getSum() > 0) {
                heap.insert(root);
            }
        }

        List<WebNode> topRoots = heap.getTopK();
        List<RankedPage> results = new ArrayList<>(topRoots.size());
        for (int i = 0; i < topRoots.size(); i++) {
            WebNode root = topRoots.get(i);
            List<ChildLink> topChildren = root.getChildren().stream()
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
}
