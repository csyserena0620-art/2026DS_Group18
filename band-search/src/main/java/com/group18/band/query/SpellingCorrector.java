package com.group18.band.query;

import java.util.ArrayList;
import java.util.HashMap;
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
 *
 * <p>編輯距離之前先比讀音（{@link Pronunciation}）：「搞舞人」和「告五人」3 個字錯 2 個，但唸起來幾乎一樣；
 * 直接打拼音（gaowuren）也能對到。讀音像的修正比較有把握（{@link Correction#soundsAlike}），搜尋時會直接採用。
 */
public final class SpellingCorrector {

    /**
     * 一個拼錯的詞與建議的標準名。
     *
     * @param distance    錯了幾個字；直接打拼音時為拼音差幾個字母
     * @param soundsAlike 唸起來和正確名稱差不多（英文則是字母幾乎相同）
     */
    public record Correction(String original, String suggestion, int distance, boolean soundsAlike) {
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

        /** 每個修正都唸起來差不多，可以直接採用而不只是提示。 */
        public boolean soundsAlike() {
            return corrections.stream().allMatch(Correction::soundsAlike);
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

    /** 拼音至少要有幾個字母才比對，太短的容易和英文單字撞在一起。 */
    static final int MIN_PINYIN_LETTERS = 6;

    /** 英文平均每錯 1 個字母至少要有這麼多個字母，才算「唸起來差不多」。 */
    private static final int LETTERS_PER_ERROR = 6;

    private static final SpellingCorrector DEFAULTS = new SpellingCorrector(KnownBands.load(), KnownBands.singers());

    /** 正規化後的名稱 → 要建議的標準名（顯示用的寫法）。 */
    private final Map<String, String> canonicalByName;

    /** 中文名稱不含聲調的拼音 → 標準名（同音的不同樂團會有多個）。 */
    private final Map<String, Set<String>> canonicalsByPinyin = new HashMap<>();

    /** 歌手名（正規化後）→ 歌手名；只用讀音比對。 */
    private final Map<String, String> singers;

    /** @param canonicalByName 名稱（任何寫法）→ 標準名；名稱會先正規化 */
    public SpellingCorrector(Map<String, String> canonicalByName) {
        this(canonicalByName, List.of());
    }

    /**
     * @param singers 歌手名，例如「田馥甄」。數量多，而且人名錯 1 個字往往就是另一個人（林俊宏不是林俊傑），
     *                所以只修正唸起來差不多的（田賦爭 → 田馥甄），不用編輯距離
     */
    public SpellingCorrector(Map<String, String> canonicalByName, List<String> singers) {
        Map<String, String> names = new LinkedHashMap<>();
        canonicalByName.forEach((name, canonical) -> {
            String key = TextNormalizer.normalize(name);
            if (!key.isEmpty()) {
                names.putIfAbsent(key, canonical);
            }
        });
        this.canonicalByName = Map.copyOf(names);
        Map<String, String> singerNames = new LinkedHashMap<>();
        for (String singer : singers) {
            String key = TextNormalizer.normalize(singer);
            if (!names.containsKey(key)) {
                singerNames.putIfAbsent(key, singer);
            }
        }
        this.singers = Map.copyOf(singerNames);
        addPinyin(names);
        addPinyin(singerNames);
    }

    private void addPinyin(Map<String, String> names) {
        names.forEach((name, canonical) -> {
            for (String pinyin : Pronunciation.spellings(name)) {
                if (pinyin.length() >= MIN_PINYIN_LETTERS) {
                    canonicalsByPinyin.computeIfAbsent(pinyin, p -> new HashSet<>()).add(canonical);
                }
            }
        });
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
        String key = TextNormalizer.normalize(term);
        return canonicalByName.containsKey(key) || singers.containsKey(key);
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
        if (max == 0 || isKnown(key)) {
            return Optional.empty();
        }
        Optional<Correction> bySound = hasCjk(key)
                ? bySound(term, key, canonicalByName, Pronunciation.DIFFERENT)
                        .or(() -> bySound(term, key, singers, Pronunciation.SIMILAR))
                : byPinyin(term, key);
        if (bySound.isPresent()) {
            return bySound;
        }
        int best = max + 1;
        Set<String> bestCanonicals = new HashSet<>();
        String bestName = "";
        boolean twoCharacters = hasCjk(key) && key.codePointCount(0, key.length()) == 2;
        for (Map.Entry<String, String> name : canonicalByName.entrySet()) {
            // 2 個字換掉 1 個、唸起來又不像，只剩一半相同，多半是別的詞（台中、台北 不是團名「台風」）
            if (twoCharacters && name.getKey().codePointCount(0, name.getKey().length()) == 2) {
                continue;
            }
            // 上限用目前最好的距離：比目前最好的還遠的名稱不必算完
            int d = EditDistance.distance(key, name.getKey(), Math.min(max, best));
            if (d < best) {
                best = d;
                bestCanonicals.clear();
                bestCanonicals.add(name.getValue());
                bestName = name.getKey();
            } else if (d == best && d <= max) {
                bestCanonicals.add(name.getValue());
            }
        }
        if (best > max || bestCanonicals.size() != 1) {
            return Optional.empty();
        }
        return Optional.of(new Correction(term, bestCanonicals.iterator().next(), best,
                !hasCjk(key) && soundsAlikeInEnglish(key, bestName)));
    }

    /**
     * 讀音最接近、而且相差不超過 max 的名稱；一樣近的有兩個以上時不確定，回傳空值。
     * 只有 2 個字的詞很容易剛好和別的詞音近（網飛／王菲），要完全同音才算有把握。
     */
    private static Optional<Correction> bySound(String term, String key, Map<String, String> names, int max) {
        int best = Integer.MAX_VALUE;
        int errors = 0;
        Set<String> canonicals = new HashSet<>();
        for (Map.Entry<String, String> name : names.entrySet()) {
            int d = Pronunciation.distance(key, name.getKey());
            if (d < 0 || d > max || d > best) {
                continue;
            }
            if (d < best) {
                best = d;
                errors = Integer.MAX_VALUE;
                canonicals.clear();
            }
            // 正體與簡體寫法同音，取字形比較接近的那個（不受走訪順序影響）
            errors = Math.min(errors, EditDistance.distance(key, name.getKey()));
            canonicals.add(name.getValue());
        }
        boolean confident = best == 0 || key.codePointCount(0, key.length()) > 2;
        return canonicals.size() != 1 ? Optional.empty()
                : Optional.of(new Correction(term, canonicals.iterator().next(), errors, confident));
    }

    /** 直接打拼音，例如 luorifeiche、qie zi dan；10 個字母以上可以錯 1 個。 */
    private Optional<Correction> byPinyin(String term, String key) {
        String pinyin = key.replaceAll("[^a-z]", "");
        if (pinyin.length() < MIN_PINYIN_LETTERS) {
            return Optional.empty();
        }
        Set<String> exact = canonicalsByPinyin.getOrDefault(pinyin, Set.of());
        int distance = 0;
        Set<String> canonicals = new HashSet<>(exact);
        if (exact.isEmpty() && pinyin.length() >= 10) {
            distance = 1;
            canonicalsByPinyin.forEach((name, bands) -> {
                if (EditDistance.distance(pinyin, name, 1) <= 1) {
                    canonicals.addAll(bands);
                }
            });
        }
        return canonicals.size() != 1 ? Optional.empty()
                : Optional.of(new Correction(term, canonicals.iterator().next(), distance, true));
    }

    /** 英文：ph 與 f、ck 與 k、重複字母視為相同後，錯的字母占比夠小。 */
    private static boolean soundsAlikeInEnglish(String term, String name) {
        String a = englishKey(term);
        return EditDistance.distance(a, englishKey(name)) * LETTERS_PER_ERROR <= a.length();
    }

    private static String englishKey(String text) {
        return text.replaceAll("[^\\p{L}\\p{N}]", "").replace("ph", "f").replace("ck", "k").replaceAll("(.)\\1+", "$1");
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
