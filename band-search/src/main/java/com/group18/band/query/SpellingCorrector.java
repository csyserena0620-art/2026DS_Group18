package com.group18.band.query;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

/**
 * 用編輯距離找出拼錯的樂團名，例如「落日非車」→ 落日飛車、「sunset rollercoster」→ 落日飛車。負責人：C
 *
 * <p>已知名稱（標準名與所有別名，見 {@link KnownBands}）逐一以 {@link EditDistance#distance(String, String, int)}
 * 比對；有上限的版本在確定超過門檻時就提早結束，數百個名稱逐一比對仍然很快。若要擴充到數萬筆，
 * 可改用 BK-tree（以編輯距離的三角不等式剪枝），目前的規模不需要。
 *
 * <p>門檻（不算空白的字數）：1 個字不修正；2～3 個字最多錯 1 個字；4 個字以上最多錯 2 個字。
 * 英文先經 {@link TextNormalizer#normalize} 轉小寫，再以字母計算：一個英文字母的資訊量比一個中文字少，
 * 所以少於 4 個字母不修正、4～5 個字母最多錯 1 個、6 個字母以上最多錯 2 個（見 {@link #maxDistance}）。
 * 距離最小的名稱有兩個以上（而且是不同樂團）時，視為不確定，不給建議。
 */
public final class SpellingCorrector {

    /** 一個拼錯的詞與建議的標準名。 */
    public record Correction(String original, String suggestion, int distance) {
    }

    /**
     * 整個查詢的建議。
     *
     * @param terms       修正後的詞（依原本的順序）
     * @param corrections 修正了哪些詞
     */
    public record Suggestion(List<String> terms, List<Correction> corrections) {

        public Suggestion {
            terms = List.copyOf(terms);
            corrections = List.copyOf(corrections);
        }

        /** 建議的查詢字串，例如「落日飛車 演唱會」。 */
        public String query() {
            return String.join(" ", terms);
        }
    }

    /** 最多把幾個相鄰的詞合起來比對（例如英文團名「no party for cao dong」是 5 個詞；查詢最多 10 個詞）。 */
    private static final int MAX_SPAN = 10;

    /** 純英文的詞至少要有幾個字母才修正：太短的詞（no、is…）換 1 個字母就變成另一個縮寫團名（io、AK…）。 */
    static final int MIN_LATIN_LETTERS = 4;

    private static final SpellingCorrector DEFAULTS = new SpellingCorrector(KnownBands.load());

    /** 正規化後的名稱 → 要建議的標準名（顯示用的寫法）。 */
    private final Map<String, String> canonicalByName;

    /** @param canonicalByName 名稱（任何寫法）→ 標準名；名稱會先正規化 */
    public SpellingCorrector(Map<String, String> canonicalByName) {
        Map<String, String> names = new LinkedHashMap<>();
        canonicalByName.forEach((name, canonical) -> {
            String key = TextNormalizer.normalize(name);
            if (!key.isEmpty()) {
                names.putIfAbsent(key, canonical);
            }
        });
        this.canonicalByName = Map.copyOf(names);
    }

    /** 別名字典與台灣樂團列表（見 {@link KnownBands#load()}）。 */
    public static SpellingCorrector defaults() {
        return DEFAULTS;
    }

    /** 已知名稱的數量。 */
    public int size() {
        return canonicalByName.size();
    }

    /** 這個詞（任何寫法）是否就是已知名稱。 */
    public boolean isKnown(String term) {
        return canonicalByName.containsKey(TextNormalizer.normalize(term));
    }

    /**
     * 這個詞最多能錯幾個字：1 個字 0、2～3 個字 1、4 個字以上 2（不算空白）。
     *
     * <p>不含中日韓文字的詞（英文）以字母數計算，而且比照中文的「字」放寬一級才算 2：
     * 少於 {@link #MIN_LATIN_LETTERS} 個字母不修正（no 換 1 個字母就變成團名 io）、4～5 個字母最多錯 1 個
     * （band 錯 2 個就變成團名 B.A.D）、6 個字母以上最多錯 2 個。
     */
    public static int maxDistance(String term) {
        String normalized = TextNormalizer.normalize(term);
        if (!hasCjk(normalized)) {
            long letters = normalized.codePoints().filter(Character::isLetter).count();
            if (letters < MIN_LATIN_LETTERS) {
                return 0;
            }
            return letters < 6 ? 1 : 2;
        }
        int length = (int) normalized.codePoints().filter(cp -> !Character.isWhitespace(cp)).count();
        if (length <= 1) {
            return 0;
        }
        return length <= 3 ? 1 : 2;
    }

    private static boolean hasCjk(String text) {
        return text.codePoints().anyMatch(cp -> {
            Character.UnicodeScript script = Character.UnicodeScript.of(cp);
            return script == Character.UnicodeScript.HAN || script == Character.UnicodeScript.HIRAGANA
                    || script == Character.UnicodeScript.KATAKANA || script == Character.UnicodeScript.HANGUL;
        });
    }

    /**
     * 單一個詞的修正；已是已知名稱、太短、找不到門檻內的名稱、或最接近的名稱不只一個時回傳空值。
     */
    public Optional<Correction> correct(String term) {
        String key = TextNormalizer.normalize(term);
        int max = maxDistance(key);
        if (max == 0 || canonicalByName.containsKey(key)) {
            return Optional.empty();
        }
        int best = max + 1;
        Set<String> bestCanonicals = new HashSet<>();
        for (Map.Entry<String, String> name : canonicalByName.entrySet()) {
            // 上限用目前最好的距離：比目前最好的還遠的名稱不必算完
            int d = EditDistance.distance(key, name.getKey(), Math.min(max, best));
            if (d < best) {
                best = d;
                bestCanonicals.clear();
                bestCanonicals.add(name.getValue());
            } else if (d == best && d <= max) {
                bestCanonicals.add(name.getValue());
            }
        }
        if (best > max || bestCanonicals.size() != 1) {
            return Optional.empty();
        }
        return Optional.of(new Correction(term, bestCanonicals.iterator().next(), best));
    }

    /**
     * 整個查詢的修正。只有 isCandidate 為 true 的詞（實體，例如樂團名；不含「演唱會」等通用詞）才會修正，
     * 相鄰的候選詞會先合起來比對（最長的優先），例如「sunset rollercoster」整個修正成「落日飛車」。
     *
     * @param terms       查詢的詞，依使用者輸入的順序（見 {@link QueryParser#terms(String)}）
     * @param isCandidate 哪些詞可以修正
     * @return 沒有任何詞需要修正時回傳空值
     */
    public Optional<Suggestion> suggest(List<String> terms, Predicate<String> isCandidate) {
        List<String> corrected = new ArrayList<>();
        List<Correction> corrections = new ArrayList<>();
        int i = 0;
        while (i < terms.size()) {
            int consumed = 0;
            for (int span = Math.min(MAX_SPAN, terms.size() - i); span >= 1 && consumed == 0; span--) {
                List<String> words = terms.subList(i, i + span);
                if (!words.stream().allMatch(isCandidate)) {
                    continue;
                }
                String phrase = String.join(" ", words);
                if (isKnown(phrase)) {
                    corrected.addAll(words);
                    consumed = span;
                    continue;
                }
                Optional<Correction> correction = correct(phrase);
                if (correction.isPresent()) {
                    corrected.add(correction.get().suggestion());
                    corrections.add(correction.get());
                    consumed = span;
                }
            }
            if (consumed == 0) {
                corrected.add(terms.get(i));
                consumed = 1;
            }
            i += consumed;
        }
        return corrections.isEmpty() ? Optional.empty() : Optional.of(new Suggestion(corrected, corrections));
    }
}
