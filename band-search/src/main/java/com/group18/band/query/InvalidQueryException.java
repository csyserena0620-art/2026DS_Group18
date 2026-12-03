package com.group18.band.query;

/**
 * 查詢格式錯誤（空白輸入、引號未成對、關鍵字過多或過長）；訊息會直接顯示給使用者。負責人：C
 */
public class InvalidQueryException extends RuntimeException {

    public InvalidQueryException(String message) {
        super(message);
    }
}
