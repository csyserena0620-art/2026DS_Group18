package com.group18.band.crawler;

/**
 * 讀取網頁失敗（連線錯誤、非 2xx、非 HTML、找不到快照）。負責人：B
 */
public class FetchException extends Exception {

    public FetchException(String message) {
        super(message);
    }

    public FetchException(String message, Throwable cause) {
        super(message, cause);
    }
}
