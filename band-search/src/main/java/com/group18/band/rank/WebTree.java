package com.group18.band.rank;

import com.group18.band.model.ScoreDetail;

import java.util.function.Consumer;
import java.util.function.Function;

/**
 * 一個種子網址的網頁階層樹。負責人：D
 */
public final class WebTree {

    public WebTree(WebNode root) {
        // TODO(D)
    }

    public WebNode root() {
        throw new UnsupportedOperationException("TODO(D)");
    }

    public int size() {
        throw new UnsupportedOperationException("TODO(D)");
    }

    /** 後序走訪：先所有子節點，再自己。 */
    public void postOrderTraverse(Consumer<WebNode> visit) {
        throw new UnsupportedOperationException("TODO(D)");
    }

    /** 後序走訪中，每個節點先 setOwnScore(scorer.apply(bodyText)) 再 calculateSum()。 */
    public void applyScores(Function<String, ScoreDetail> scorer) {
        throw new UnsupportedOperationException("TODO(D)");
    }
}
