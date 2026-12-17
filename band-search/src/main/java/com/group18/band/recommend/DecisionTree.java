package com.group18.band.recommend;

import com.group18.band.model.RecommendRequest;
import com.group18.band.model.Recommendation;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 探索推薦用的決策樹，規則見 docs/plan/01-architecture.md §6.4。負責人：D
 */
public final class DecisionTree {

    private final DecisionNode root;

    private DecisionTree(DecisionNode root) {
        this.root = root;
    }

    /** 高度 h = 2：goal → taiwanOnly。 */
    public static DecisionTree defaultTree() {
        DecisionNode liveNode = DecisionNode.question("taiwanOnly", Map.of(
                "true", DecisionNode.leaf(
                        List.of("演唱會", "台灣"),
                        "尋找台灣的演唱會與展演資訊。"),
                "false", DecisionNode.leaf(
                        List.of("演唱會"),
                        "尋找演唱會與展演資訊。")));
        DecisionNode root = DecisionNode.question("goal", Map.of(
                "live", liveNode,
                "works", DecisionNode.leaf(
                        List.of("成名曲"),
                        "探索樂團的代表作品。"),
                "style", DecisionNode.leaf(
                        List.of("曲風"),
                        "了解樂團的音樂曲風。")));
        return new DecisionTree(root);
    }

    /** O(h)；答案不足時回傳 complete=false 並列出 missing。 */
    public Recommendation evaluate(RecommendRequest ans) {
        DecisionNode node = root;
        while (!node.isLeaf()) {
            String key = node.key();
            String answer = answerFor(ans, key);
            if (answer == null || answer.isBlank()) {
                return incomplete(key);
            }

            node = node.branches().get(answer);
            if (node == null) {
                return incomplete(key);
            }
        }

        List<String> keywords = new ArrayList<>(node.keywords());
        if ("style".equals(ans.goal()) && ans.genre() != null && !ans.genre().isBlank()) {
            keywords.add(ans.genre().trim());
        }
        List<String> suggestedKeywords = List.copyOf(keywords);
        return new Recommendation(
                true,
                List.of(),
                suggestedKeywords,
                suggestedQuery(ans.band(), suggestedKeywords),
                node.explanation());
    }

    private static String answerFor(RecommendRequest ans, String key) {
        if (ans == null) {
            return null;
        }
        return switch (key) {
            case "goal" -> ans.goal();
            case "taiwanOnly" -> ans.taiwanOnly() == null ? null : ans.taiwanOnly().toString();
            default -> throw new IllegalStateException("Unknown decision key: " + key);
        };
    }

    private static Recommendation incomplete(String missing) {
        return new Recommendation(false, List.of(missing), List.of(), "", "");
    }

    private static String suggestedQuery(String band, List<String> keywords) {
        List<String> terms = new ArrayList<>();
        if (band != null && !band.isBlank()) {
            terms.add(quoteIfNeeded(band.trim()));
        }
        keywords.forEach(keyword -> terms.add(quoteIfNeeded(keyword)));
        return String.join(" ", terms);
    }

    /** 含空白的詞加上雙引號，搜尋時才不會被拆開；使用者自己加過引號的不重複加。 */
    private static String quoteIfNeeded(String term) {
        boolean containsWhitespace = term.codePoints().anyMatch(Character::isWhitespace);
        boolean quoted = term.codePoints().anyMatch(c -> c == '"' || c == '“' || c == '”' || c == '＂');
        return containsWhitespace && !quoted ? "\"" + term + "\"" : term;
    }
}
