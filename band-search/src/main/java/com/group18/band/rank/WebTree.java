package com.group18.band.rank;

import com.group18.band.model.ScoreDetail;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * 一個種子網址的網頁階層樹。負責人：D
 */
public final class WebTree {

    private final WebNode root;

    public WebTree(WebNode root) {
        this.root = Objects.requireNonNull(root, "root");
    }

    public WebNode root() {
        return root;
    }

    public int size() {
        int count = 0;
        Deque<WebNode> pending = new ArrayDeque<>();
        pending.push(root);
        while (!pending.isEmpty()) {
            WebNode node = pending.pop();
            count++;
            for (WebNode child : node.getChildren()) {
                pending.push(child);
            }
        }
        return count;
    }

    /** 後序走訪：先所有子節點，再自己。 */
    public void postOrderTraverse(Consumer<WebNode> visit) {
        Objects.requireNonNull(visit, "visit");
        Deque<TraversalFrame> pending = new ArrayDeque<>();
        pending.push(new TraversalFrame(root, false));
        while (!pending.isEmpty()) {
            TraversalFrame frame = pending.pop();
            if (frame.expanded()) {
                visit.accept(frame.node());
                continue;
            }

            pending.push(new TraversalFrame(frame.node(), true));
            List<WebNode> children = frame.node().getChildren();
            for (int i = children.size() - 1; i >= 0; i--) {
                pending.push(new TraversalFrame(children.get(i), false));
            }
        }
    }

    /** 後序走訪中，每個節點先 setOwnScore(scorer.apply(bodyText)) 再 calculateSum()。 */
    public void applyScores(Function<String, ScoreDetail> scorer) {
        Objects.requireNonNull(scorer, "scorer");
        postOrderTraverse(node -> {
            node.setOwnScore(scorer.apply(node.getBodyText()));
            node.calculateSum();
        });
    }

    private record TraversalFrame(WebNode node, boolean expanded) {
    }
}
