package com.group18.band.query;

import com.group18.band.model.Keyword;

import java.util.List;
import java.util.Set;

/**
 * 使用者想找哪一類音樂資訊。負責人：C
 *
 * <p>依查詢中的「意圖詞」判斷，例如「落日飛車 演唱會」是 {@link #LIVE}、「告五人 成名曲」是 {@link #SONG}。
 * 意圖決定兩件事：到外部搜尋時要加哪些詞（{@link #searchSuffix()}），以及哪些網站的結果要往前排
 * （{@link #favoredHosts()}，例如找演唱會時售票網站較可信）。
 *
 * <p>同時出現多種意圖詞時，依 LIVE → SONG → STYLE 的順序取第一個符合的。
 */
public enum SearchIntent {

    /** 演唱會、售票、音樂祭。 */
    LIVE("演唱會 售票 演出",
            Set.of("演唱會", "售票", "音樂祭", "音乐祭", "音樂節", "音乐节", "場次", "演出", "巡迴", "表演", "live",
                    "livehouse", "卡司", "拼盤"),
            List.of("kktix.com", "kktix.cc", "tixcraft.com", "indievox.com", "ticketplus.com.tw", "accupass.com",
                    "kham.com.tw", "ibon.com.tw", "legacy.com.tw", "zepp.co.jp", "thewall.tw")),

    /** 歌曲、專輯、代表作。 */
    SONG("歌曲 代表作 專輯",
            Set.of("成名曲", "歌曲", "歌", "新歌", "專輯", "专辑", "單曲", "单曲", "歌詞", "歌词", "mv", "作品", "歌單"),
            List.of("kkbox.com", "spotify.com", "youtube.com", "music.apple.com", "streetvoice.com", "wikipedia.org")),

    /** 曲風、音樂類型。 */
    STYLE("樂團 音樂風格",
            Set.of("曲風", "風格", "风格", "類型", "类型"),
            List.of("wikipedia.org", "streetvoice.com")),

    /** 沒有特定意圖，例如只輸入樂團名。 */
    GENERAL("音樂 歌曲",
            Set.of("樂團", "音樂", "音乐", "歌手", "樂手", "成員", "成员", "團員", "主唱", "介紹", "介绍", "簡介",
                    "台灣", "台湾", "獨立", "独立", "資訊", "消息"),
            List.of("wikipedia.org", "streetvoice.com"));

    private static final List<SearchIntent> PRIORITY = List.of(LIVE, SONG, STYLE);

    private final String searchSuffix;
    private final Set<String> words;
    private final List<String> favoredHosts;

    SearchIntent(String searchSuffix, Set<String> words, List<String> favoredHosts) {
        this.searchSuffix = searchSuffix;
        this.words = words;
        this.favoredHosts = favoredHosts;
    }

    /** 依關鍵字（已正規化、已換成同義詞的標準詞）判斷意圖；沒有任何意圖詞時為 {@link #GENERAL}。 */
    public static SearchIntent detect(List<Keyword> keywords) {
        for (SearchIntent intent : PRIORITY) {
            for (Keyword keyword : keywords) {
                if (intent.words.contains(keyword.text())) {
                    return intent;
                }
            }
        }
        return GENERAL;
    }

    /** 是否為任何一種意圖詞或一般詞；不是的話多半是樂團名、歌名、場地名等「實體」。 */
    public static boolean isIntentWord(String normalizedText) {
        for (SearchIntent intent : values()) {
            if (intent.words.contains(normalizedText)) {
                return true;
            }
        }
        return false;
    }

    /** 到外部搜尋時接在實體後面的詞，例如「茄子蛋」＋「演唱會 售票 演出」。 */
    public String searchSuffix() {
        return searchSuffix;
    }

    /** 這種意圖的詞。 */
    Set<String> words() {
        return words;
    }

    /** 這類資訊較可信的網站（網域，含子網域）。 */
    public List<String> favoredHosts() {
        return favoredHosts;
    }

    /** host 是否為偏好網站或其子網域；host 為 null 時回傳 false。 */
    public boolean favors(String host) {
        if (host == null) {
            return false;
        }
        for (String favored : favoredHosts) {
            if (host.equals(favored) || host.endsWith("." + favored)) {
                return true;
            }
        }
        return false;
    }
}
