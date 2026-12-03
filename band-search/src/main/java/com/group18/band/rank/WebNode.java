package com.group18.band.rank;

import com.group18.band.model.ScoreDetail;

import java.util.List;
import java.util.Map;

/**
 * 網頁階層中的一個節點。負責人：D
 */
public final class WebNode {

    public WebNode(String url, String title, String bodyText) {
        // TODO(D)
    }

    public void addChild(WebNode child) {
        throw new UnsupportedOperationException("TODO(D)");
    }

    /** 寫入 ownScore 與 ownHits（覆寫舊值）。 */
    public void setOwnScore(ScoreDetail d) {
        throw new UnsupportedOperationException("TODO(D)");
    }

    /** 假設子節點已算好：sum = ownScore + Σ child.sum；totalHits 同樣合併子節點。 */
    public void calculateSum() {
        throw new UnsupportedOperationException("TODO(D)");
    }

    public String getUrl() {
        throw new UnsupportedOperationException("TODO(D)");
    }

    public String getTitle() {
        throw new UnsupportedOperationException("TODO(D)");
    }

    public String getBodyText() {
        throw new UnsupportedOperationException("TODO(D)");
    }

    public List<WebNode> getChildren() {
        throw new UnsupportedOperationException("TODO(D)");
    }

    public double getOwnScore() {
        throw new UnsupportedOperationException("TODO(D)");
    }

    public Map<String, Integer> getOwnHits() {
        throw new UnsupportedOperationException("TODO(D)");
    }

    public double getSum() {
        throw new UnsupportedOperationException("TODO(D)");
    }

    public Map<String, Integer> getTotalHits() {
        throw new UnsupportedOperationException("TODO(D)");
    }
}
