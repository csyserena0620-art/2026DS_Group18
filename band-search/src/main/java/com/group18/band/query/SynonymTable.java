package com.group18.band.query;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 同義詞表：同一組的詞算成同一個關鍵字，以第一個詞（標準詞）顯示與查權重。負責人：C
 *
 * <p>例如查詢「音樂類型」會變成關鍵字「曲風」，計分時網頁裡的「曲風」「音樂類型」「樂風」都算命中「曲風」。
 * 太常見的詞（風格、類型、演出、live）容易誤判，刻意不列入。
 *
 * <p>預設表另外併入 {@link BandAliases} 的樂團別名，例如「Sunset Rollercoaster」「落日飞车」都算成「落日飛車」；
 * 以及 {@link KnownEntertainers} 的舊藝名，例如「郁芳」算成「郁方」。
 */
public final class SynonymTable {

    private static final List<List<String>> TERM_GROUPS = List.of(
            List.of("演唱會", "演唱会", "巡迴演唱會", "巡迴演出", "巡演", "音樂會", "音乐会", "專場"),
            List.of("成名曲", "代表作品", "代表作", "代表曲", "代表歌曲", "招牌曲", "主打歌"),
            List.of("曲風", "曲风", "音樂類型", "音乐类型", "音樂風格", "音乐风格", "樂風"),
            List.of("樂團", "乐团", "樂隊", "乐队"),
            List.of("售票", "购票", "購票", "門票", "门票", "票券", "訂票", "订票", "搶票", "抢票"));

    private static final List<List<String>> DEFAULT_GROUPS = concat(concat(TERM_GROUPS, BandAliases.load()), KnownEntertainers.groups());

    /** 長的詞排前面，計次時先比對「代表作品」再比對「代表作」。必須宣告在 DEFAULTS 之前，否則建立預設表時仍是 null。 */
    private static final Comparator<String> LONGEST_FIRST =
            Comparator.comparingInt(String::length).reversed().thenComparing(Comparator.naturalOrder());

    private static final SynonymTable DEFAULTS = new SynonymTable(DEFAULT_GROUPS);
    private static final SynonymTable NONE = new SynonymTable(List.of());

    private final Map<String, String> canonicalOf = new HashMap<>();
    private final Map<String, List<String>> variantsOf = new HashMap<>();

    /**
     * @param groups 每組第一個詞為標準詞；詞會先經過 {@link TextNormalizer#normalize}，同一個詞不可出現在兩組
     */
    public SynonymTable(List<List<String>> groups) {
        for (List<String> group : groups) {
            Set<String> terms = new LinkedHashSet<>();
            for (String term : group) {
                String normalized = TextNormalizer.normalize(term);
                if (!normalized.isEmpty()) {
                    terms.add(normalized);
                }
            }
            if (terms.isEmpty()) {
                continue;
            }
            String canonical = terms.iterator().next();
            for (String term : terms) {
                String previous = canonicalOf.putIfAbsent(term, canonical);
                if (previous != null && !previous.equals(canonical)) {
                    throw new IllegalArgumentException("同義詞「" + term + "」同時屬於「" + previous + "」與「" + canonical + "」");
                }
            }
            List<String> variants = new ArrayList<>(terms);
            variants.sort(LONGEST_FIRST);
            variantsOf.put(canonical, List.copyOf(variants));
        }
    }

    private static List<List<String>> concat(List<List<String>> first, List<List<String>> second) {
        List<List<String>> all = new ArrayList<>(first);
        all.addAll(second);
        return List.copyOf(all);
    }

    /** 演唱會、成名曲、曲風、樂團、售票五組（含簡體寫法），加上樂團別名字典與演藝人員的舊藝名。 */
    public static SynonymTable defaults() {
        return DEFAULTS;
    }

    /** 不做任何同義詞合併。 */
    public static SynonymTable none() {
        return NONE;
    }

    /** 已正規化的詞若屬於某組，回傳該組標準詞；否則原樣回傳。 */
    public String canonical(String normalizedTerm) {
        return canonicalOf.getOrDefault(normalizedTerm, normalizedTerm);
    }

    /** 計分時要比對的所有寫法（含自己），長的在前；不屬於任何組時只有自己。 */
    public List<String> variants(String normalizedTerm) {
        List<String> variants = variantsOf.get(canonical(normalizedTerm));
        return variants != null ? variants : List.of(normalizedTerm);
    }
}
