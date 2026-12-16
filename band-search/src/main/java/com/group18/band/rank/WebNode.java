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

    /** 子頁總分加到母頁時乘上的折扣，避免綜合型頁面靠大量子頁永遠排第一。 */
    public static final double CHILD_WEIGHT = 0.5;

    private final String url;
    private final String title;
    private final String bodyText;
    private final List<WebNode> children = new ArrayList<>();
    private boolean countedInParent = true;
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

    /**
     * 假設子節點已算好：sum = ownScore + {@value #CHILD_WEIGHT} × 子頁貢獻（有上限，見
     * {@link #calculateSum(double, boolean)}）；totalHits 同樣合併子節點。
     * 標記為不計入母頁的子節點（例如本身也是種子的頁面）不加分數也不加命中次數。
     */
    public void calculateSum() {
        calculateSum(CHILD_WEIGHT, true);
    }

    /**
     * 同 {@link #calculateSum()}，但子頁的計算方式由呼叫端指定；計畫書的 T(p) = B(p) + Σ T(c) 即 (1, false)。
     *
     * <p>capChildren 為 true 時，所有子頁合計最多只算到和母頁自身一樣多，避免只是順帶提到關鍵字的首頁靠很多子頁衝高；
     * 但至少會算最高分的那一個子頁，首頁沒有（或幾乎沒有）關鍵字、內容都在子頁的網站才不會消失。
     * 也就是 子頁貢獻 = max(min(Σ child.sum, ownScore), max child.sum)。
     */
    public void calculateSum(double childWeight, boolean capChildren) {
        double childSum = 0;
        double bestChild = 0;
        Map<String, Integer> hits = new HashMap<>(ownHits);
        for (WebNode child : children) {
            if (!child.countedInParent) {
                continue;
            }
            childSum += child.sum;
            bestChild = Math.max(bestChild, child.sum);
            child.totalHits.forEach((keyword, count) -> hits.merge(keyword, count, Integer::sum));
        }
        sum = ownScore + childWeight * (capChildren ? Math.max(Math.min(childSum, ownScore), bestChild) : childSum);
        totalHits = Map.copyOf(hits);
    }

    /** 設為 false 時，這個節點（含它的子樹）不再加回母頁；它自己的分數照算。 */
    public void setCountedInParent(boolean countedInParent) {
        this.countedInParent = countedInParent;
    }

    public boolean isCountedInParent() {
        return countedInParent;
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
