package com.group18.band.query;

/**
 * 查詢沒有任何可用的字（空白輸入）；其他格式問題由 QueryParser 寬鬆處理；訊息會直接顯示給使用者。負責人：C
 */
public class InvalidQueryException extends RuntimeException {

    public InvalidQueryException(String message) {
        super(message);
    }
}
