package com.group18.band.related;

/**
 * 到外部找相關頁面時要找哪一類內容；搜尋時會在使用者關鍵字後面加上對應的詞。
 */
public enum Topic {

    /** 音樂相關，例如寶可夢 → 寶可夢動畫音樂列表。 */
    MUSIC("音樂", "音樂 歌曲"),

    /** 演藝相關（藝人、演員、影視作品），音樂相關找不到時才使用。 */
    ENTERTAINMENT("演員", "藝人 演員 演藝");

    private final String wikipediaSuffix;
    private final String tavilySuffix;

    Topic(String wikipediaSuffix, String tavilySuffix) {
        this.wikipediaSuffix = wikipediaSuffix;
        this.tavilySuffix = tavilySuffix;
    }

    /** 維基百科全文搜尋會要求每個詞都出現，所以只加一個詞。 */
    public String wikipediaSuffix() {
        return wikipediaSuffix;
    }

    public String tavilySuffix() {
        return tavilySuffix;
    }
}
