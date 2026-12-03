package com.group18.band.query;

import com.group18.band.model.ParsedQuery;

/**
 * 將使用者輸入解析為關鍵字清單。負責人：C
 */
public final class QueryParser {

    public QueryParser(WeightTable weights) {
        // TODO(C)
    }

    /**
     * 空白分隔；"..."、“...” 內視為一個詞組；先 normalize 再切詞。
     *
     * @throws InvalidQueryException 空白輸入、引號未成對、超過 10 個關鍵字、單一關鍵字超過 50 字
     */
    public ParsedQuery parse(String raw) {
        throw new UnsupportedOperationException("TODO(C)");
    }
}
