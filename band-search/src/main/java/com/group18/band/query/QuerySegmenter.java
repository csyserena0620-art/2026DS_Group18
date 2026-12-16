package com.group18.band.query;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Set;

/**
 * 把沒打空格的查詢切開，例如「落日飛車演唱會」→「落日飛車」「演唱會」。負責人：C
 *
 * <p>用 {@link TermTrie} 從左到右做最長匹配，字典是已知的樂團與歌手名、同義詞表和意圖詞。切錯比不切更糟
 * （「獨立音樂」切開後意思就不同了），所以只在兩種情況下切：
 * <ol>
 *   <li>整個詞剛好由已知的詞組成，而且其中有樂團或歌手名：「告五人的歌」→「告五人」「歌」；</li>
 *   <li>結尾是演唱會、成名曲、曲風、售票（或同義詞）：前面剩下的當成一個詞，不在字典裡也可以，
 *       「Legacy演唱會」→「legacy」「演唱會」；拼錯的「落日非車演唱會」切開後才有辦法修正拼字。</li>
 * </ol>
 * 整個詞本身就在字典裡時不切（「巡迴演唱會」「滅火器樂團」）。
 */
public final class QuerySegmenter {

    /** 夾在詞和詞之間、可以略過的字。 */
    private static final Set<Character> PARTICLES = Set.of('的', '之', '和', '與', '跟', '及', '、', ',');

    /** 意思明確、可以從詞尾切下來的通用詞（含同義詞）。樂團、音樂、歌常是別的詞的一部分，不列入。 */
    private static final List<String> SUFFIX_TERMS = List.of("演唱會", "成名曲", "曲風", "售票");

    /** 名稱至少要兩個字，只有一個字的太容易誤切。 */
    private static final int MIN_NAME_LENGTH = 2;

    private static final QuerySegmenter DEFAULTS = createDefaults();

    private final TermTrie dictionary = new TermTrie();
    private final Set<String> names = new HashSet<>();
    private final Set<String> suffixes = new HashSet<>();

    /**
     * @param names       樂團與歌手名（任何寫法）
     * @param commonTerms 其他已知的詞，例如意圖詞
     * @param suffixes    可以直接從詞尾切下來的詞，也算已知的詞
     */
    QuerySegmenter(Iterable<String> names, Iterable<String> commonTerms, Iterable<String> suffixes) {
        for (String name : names) {
            String normalized = TextNormalizer.normalize(name);
            if (normalized.length() >= MIN_NAME_LENGTH) {
                this.names.add(normalized);
                dictionary.add(normalized);
            }
        }
        commonTerms.forEach(term -> dictionary.add(TextNormalizer.normalize(term)));
        for (String suffix : suffixes) {
            String normalized = TextNormalizer.normalize(suffix);
            this.suffixes.add(normalized);
            dictionary.add(normalized);
        }
    }

    private static QuerySegmenter createDefaults() {
        SynonymTable synonyms = SynonymTable.defaults();
        List<String> names = new ArrayList<>(KnownBands.load().keySet());
        names.addAll(KnownBands.singers());
        List<String> common = new ArrayList<>(synonyms.variants("樂團"));
        for (SearchIntent intent : SearchIntent.values()) {
            common.addAll(intent.words());
        }
        List<String> suffixes = SUFFIX_TERMS.stream().flatMap(term -> synonyms.variants(term).stream()).toList();
        return new QuerySegmenter(names, common, suffixes);
    }

    public static QuerySegmenter defaults() {
        return DEFAULTS;
    }

    /** @param term 已正規化、不含空白的一個詞；不需要切時回傳只有它自己的清單 */
    public List<String> split(String term) {
        if (dictionary.contains(term)) {
            return List.of(term);
        }
        List<String> known = splitIntoKnownTerms(term);
        return known.isEmpty() ? splitSuffixes(term) : known;
    }

    /** 整個詞都由已知的詞（和可略過的字）組成，而且至少有一個名稱；否則回傳空清單。 */
    private List<String> splitIntoKnownTerms(String term) {
        List<String> parts = new ArrayList<>();
        boolean hasName = false;
        int i = 0;
        while (i < term.length()) {
            int end = dictionary.longestMatch(term, i);
            if (end > 0) {
                String part = term.substring(i, end);
                parts.add(part);
                hasName |= names.contains(part);
                i = end;
            } else if (PARTICLES.contains(term.charAt(i))) {
                i++;
            } else {
                return List.of();
            }
        }
        return hasName ? parts : List.of();
    }

    /** 從詞尾一次切下一個明確的通用詞；前面剩下不到兩個字時不切。 */
    private List<String> splitSuffixes(String term) {
        LinkedList<String> parts = new LinkedList<>();
        String rest = term;
        String suffix;
        while ((suffix = longestSuffix(rest)) != null) {
            String before = withoutTrailingParticles(rest.substring(0, rest.length() - suffix.length()));
            if (before.codePointCount(0, before.length()) < MIN_NAME_LENGTH) {
                break;
            }
            parts.addFirst(suffix);
            rest = before;
        }
        parts.addFirst(rest);
        return List.copyOf(parts);
    }

    private String longestSuffix(String text) {
        String longest = null;
        for (String suffix : suffixes) {
            if (text.endsWith(suffix) && (longest == null || suffix.length() > longest.length())) {
                longest = suffix;
            }
        }
        return longest;
    }

    private static String withoutTrailingParticles(String text) {
        int end = text.length();
        while (end > 0 && PARTICLES.contains(text.charAt(end - 1))) {
            end--;
        }
        return text.substring(0, end);
    }
}
