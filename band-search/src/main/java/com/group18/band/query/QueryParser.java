package com.group18.band.query;

import com.group18.band.model.Keyword;
import com.group18.band.model.ParsedQuery;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * 將使用者輸入解析為關鍵字清單。負責人：C
 */
public final class QueryParser {

    private static final int MAX_KEYWORDS = 10;
    private static final int MAX_KEYWORD_LENGTH = 50;

    private final WeightTable weights;
    private final SynonymTable synonyms;
    /** 是不是已知的樂團或歌手名；用來合併沒加引號的多字團名。 */
    private final Predicate<String> isKnownName;
    private final QuerySegmenter segmenter = QuerySegmenter.defaults();

    /** 使用預設同義詞表。 */
    public QueryParser(WeightTable weights) {
        this(weights, SynonymTable.defaults());
    }

    public QueryParser(WeightTable weights, SynonymTable synonyms) {
        this(weights, synonyms, SpellingCorrector.defaults()::isKnown);
    }

    /** @param isKnownName 相鄰的詞接起來符合時合併成一個詞；計畫書基準不合併，傳入一律為 false 的條件 */
    QueryParser(WeightTable weights, SynonymTable synonyms, Predicate<String> isKnownName) {
        this.weights = weights;
        this.synonyms = synonyms;
        this.isKnownName = isKnownName;
    }

    /**
     * 空白分隔；"..."、“...” 內視為一個詞組；先 normalize 再切詞。
     * 沒打空格的詞由 {@link QuerySegmenter} 切開，例如「落日飛車演唱會」；加了引號的不切。
     * 同義詞換成標準詞後再查權重、去重，例如「音樂類型 曲風」只剩一個關鍵字「曲風」。
     *
     * <p>為了讓任何輸入都能搜尋，格式問題一律寬鬆處理而不報錯：引號未成對時視為在結尾關閉、
     * 超過 10 個關鍵字只取前 10 個、單一關鍵字超過 50 字就截斷。
     * 只有引號（例如 {@code "}、{@code “”}）時回傳空的關鍵字清單，由搜尋改列推薦結果。
     *
     * @throws InvalidQueryException 只有在輸入完全空白（null、空字串或只有空白字元）時
     */
    public ParsedQuery parse(String raw) {
        String normalized = TextNormalizer.normalize(raw);
        if (normalized.isEmpty()) {
            throw new InvalidQueryException("請輸入關鍵字");
        }
        OrderedList keywords = new OrderedList();
        for (String term : terms(raw)) {
            String canonical = synonyms.canonical(term);
            keywords.add(new Keyword(canonical, weights.weightOf(canonical)));
        }
        return new ParsedQuery(raw, keywords.toList());
    }

    /**
     * 查詢中的詞，依使用者輸入的順序、還沒換成同義詞的標準詞（已正規化、已合併已知詞組、已截斷）。
     * 拼字提示用它組出「你是不是要找：落日飛車 演唱會」；{@link #parse} 的關鍵字則已依權重重新排序。
     * 輸入完全空白時回傳空清單。
     */
    public List<String> terms(String raw) {
        List<String> terms = joinKnownPhrases(splitTerms(TextNormalizer.normalize(raw)));
        if (terms.size() > MAX_KEYWORDS) {
            terms = terms.subList(0, MAX_KEYWORDS);
        }
        return terms.stream().map(QueryParser::truncate).toList();
    }

    /** 這個詞換成同義詞表（含樂團別名）的標準詞。 */
    public String canonical(String term) {
        return synonyms.canonical(term);
    }

    /** 最多把幾個相鄰的詞合併成一個已知詞組；名單中最長的「No Party For Cao Dong」是 5 個詞。 */
    static final int MAX_PHRASE_WORDS = 5;

    /**
     * 沒加引號的多字英文名，例如「Sunset Rollercoaster 演唱會」：相鄰的詞以空格接起來若是同義詞表（含樂團別名）
     * 裡的詞，或是樂團、歌手名單裡的名稱（例如沒有別名的「Tizzy Bac」），就合併成一個詞，優先合併最長的。
     */
    private List<String> joinKnownPhrases(List<String> terms) {
        List<String> joined = new ArrayList<>();
        int i = 0;
        while (i < terms.size()) {
            int take = 1;
            for (int n = Math.min(MAX_PHRASE_WORDS, terms.size() - i); n >= 2; n--) {
                String phrase = String.join(" ", terms.subList(i, i + n));
                if (!synonyms.canonical(phrase).equals(phrase) || synonyms.variants(phrase).size() > 1
                        || isKnownName.test(phrase)) {
                    take = n;
                    break;
                }
            }
            joined.add(String.join(" ", terms.subList(i, i + take)));
            i += take;
        }
        return joined;
    }

    /** 依 Unicode 字元（code point）截到 50 字，避免把代理對切成一半。 */
    private static String truncate(String term) {
        if (term.codePointCount(0, term.length()) <= MAX_KEYWORD_LENGTH) {
            return term;
        }
        return term.substring(0, term.offsetByCodePoints(0, MAX_KEYWORD_LENGTH));
    }

    private List<String> splitTerms(String query) {
        List<String> terms = new ArrayList<>();
        StringBuilder token = new StringBuilder();
        boolean inQuotes = false;
        boolean quoted = false;
        for (int i = 0; i < query.length(); i++) {
            char character = query.charAt(i);
            if (character == '"' || character == '“' || character == '”') {
                inQuotes = !inQuotes;
                quoted = true;
            } else if (character == ' ' && !inQuotes) {
                finishTerm(terms, token, quoted);
                quoted = false;
            } else {
                token.append(character);
            }
        }
        // 引號未成對：視為在結尾關閉，剩下的字當成一個詞組
        finishTerm(terms, token, quoted);
        return terms;
    }

    private void finishTerm(List<String> terms, StringBuilder token, boolean quoted) {
        String term = token.toString().trim();
        if (!term.isEmpty()) {
            terms.addAll(quoted ? List.of(term) : segmenter.split(term));
        }
        token.setLength(0);
    }
}
