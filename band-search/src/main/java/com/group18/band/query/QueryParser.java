package com.group18.band.query;

import com.group18.band.model.Keyword;
import com.group18.band.model.ParsedQuery;

import java.util.ArrayList;
import java.util.List;

/**
 * 將使用者輸入解析為關鍵字清單。負責人：C
 */
public final class QueryParser {

    private static final int MAX_KEYWORDS = 10;
    private static final int MAX_KEYWORD_LENGTH = 50;

    private final WeightTable weights;
    private final SynonymTable synonyms;

    /** 使用預設同義詞表。 */
    public QueryParser(WeightTable weights) {
        this(weights, SynonymTable.defaults());
    }

    public QueryParser(WeightTable weights, SynonymTable synonyms) {
        this.weights = weights;
        this.synonyms = synonyms;
    }

    /**
     * 空白分隔；"..."、“...” 內視為一個詞組；先 normalize 再切詞。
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
        List<String> terms = splitTerms(normalized);
        if (terms.size() > MAX_KEYWORDS) {
            terms = terms.subList(0, MAX_KEYWORDS);
        }

        OrderedList keywords = new OrderedList();
        for (String term : terms) {
            String canonical = synonyms.canonical(truncate(term));
            keywords.add(new Keyword(canonical, weights.weightOf(canonical)));
        }
        return new ParsedQuery(raw, keywords.toList());
    }

    /** 依 Unicode 字元（code point）截到 50 字，避免把代理對切成一半。 */
    private static String truncate(String term) {
        if (term.codePointCount(0, term.length()) <= MAX_KEYWORD_LENGTH) {
            return term;
        }
        return term.substring(0, term.offsetByCodePoints(0, MAX_KEYWORD_LENGTH));
    }

    private static List<String> splitTerms(String query) {
        List<String> terms = new ArrayList<>();
        StringBuilder token = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < query.length(); i++) {
            char character = query.charAt(i);
            if (character == '"' || character == '“' || character == '”') {
                inQuotes = !inQuotes;
            } else if (character == ' ' && !inQuotes) {
                finishTerm(terms, token);
            } else {
                token.append(character);
            }
        }
        // 引號未成對：視為在結尾關閉，剩下的字當成一個詞組
        finishTerm(terms, token);
        return terms;
    }

    private static void finishTerm(List<String> terms, StringBuilder token) {
        String term = token.toString().trim();
        if (!term.isEmpty()) {
            terms.add(term);
        }
        token.setLength(0);
    }
}
