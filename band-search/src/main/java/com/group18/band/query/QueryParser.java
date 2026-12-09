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
     * @throws InvalidQueryException 空白輸入、引號未成對、去重前超過 10 個非空關鍵字、單一關鍵字超過 50 字
     */
    public ParsedQuery parse(String raw) {
        List<String> terms = splitTerms(TextNormalizer.normalize(raw));
        if (terms.isEmpty()) {
            throw new InvalidQueryException("請輸入關鍵字");
        }
        if (terms.size() > MAX_KEYWORDS) {
            throw new InvalidQueryException("關鍵字最多 10 個");
        }

        OrderedList keywords = new OrderedList();
        for (String term : terms) {
            if (term.codePointCount(0, term.length()) > MAX_KEYWORD_LENGTH) {
                throw new InvalidQueryException("單一關鍵字最多 50 字");
            }
            String canonical = synonyms.canonical(term);
            keywords.add(new Keyword(canonical, weights.weightOf(canonical)));
        }
        return new ParsedQuery(raw, keywords.toList());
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
        if (inQuotes) {
            throw new InvalidQueryException("引號未成對");
        }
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
