package com.group18.band.rank;

import com.group18.band.model.ScoreDetail;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 網頁階層中的一個節點。負責人：D
 */
public final class WebNode {

    private final String url;
    private final String title;
    private final String bodyText;
    private final List<WebNode> children = new ArrayList<>();
    private double ownScore;
    private Map<String, Integer> ownHits = Map.of();
    private double sum;
    private Map<String, Integer> totalHits = Map.of();

    public WebNode(String url, String title, String bodyText) {
        this.url = url;
        this.title = title;
        this.bodyText = bodyText;
    }

    public void addChild(WebNode child) {
        children.add(child);
    }

    /** 寫入 ownScore 與 ownHits（覆寫舊值）。 */
    public void setOwnScore(ScoreDetail d) {
        ownScore = d.score();
        ownHits = Map.copyOf(d.hits());
    }

    /** 假設子節點已算好：sum = ownScore + Σ child.sum；totalHits 同樣合併子節點。 */
    public void calculateSum() {
        sum = ownScore;
        Map<String, Integer> hits = new HashMap<>(ownHits);
        for (WebNode child : children) {
            sum += child.sum;
            child.totalHits.forEach((keyword, count) -> hits.merge(keyword, count, Integer::sum));
        }
        totalHits = Map.copyOf(hits);
    }

    public String getUrl() {
        return url;
    }

    public String getTitle() {
        return title;
    }

    public String getBodyText() {
        return bodyText;
    }

    public List<WebNode> getChildren() {
        return List.copyOf(children);
    }

    public double getOwnScore() {
        return ownScore;
    }

    public Map<String, Integer> getOwnHits() {
        return ownHits;
    }

    public double getSum() {
        return sum;
    }

    public Map<String, Integer> getTotalHits() {
        return totalHits;
    }
}
