package com.group18.band.query;

import com.group18.band.model.Keyword;
import com.group18.band.model.RankedPage;
import com.group18.band.rank.RankHeap;

import java.net.URI;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 依查詢意圖與實體調整排名。負責人：C
 *
 * <p>關鍵字計分只知道「詞出現幾次」，分不出「這頁就是在講落日飛車」和「這頁只是順便提到落日飛車」。
 * 這裡在原本的總分 T(p) 上乘一個倍數，再重新排序：
 * <ul>
 *   <li>沒提到全部實體（例如搜「茄子蛋 演唱會」，頁面只有演唱會）：× {@value #MISSING_ENTITY}；</li>
 *   <li>這頁是在講它（標題有全部實體，或每個實體都出現至少 {@value #MIN_ENTITY_HITS} 次）：× {@value #ABOUT_ENTITY}；</li>
 *   <li>網站適合這個意圖（找演唱會時的售票網站、找歌時的 KKBOX）且提到全部實體：× {@value #FAVORED_SITE}；</li>
 *   <li>外部搜尋引擎排第 r 名的頁面：× (1 + {@value #ENGINE_WEIGHT} × ({@value #ENGINE_K} + 1) / ({@value #ENGINE_K} + r))，
 *       第 1 名 × 1.5、第 5 名 × 1.3、第 15 名 × 1.15，搜尋引擎排越前面越可信；</li>
 *   <li>找演唱會時，頁面上有近期（一年內）的場次：× {@value #UPCOMING_EVENT}；
 *       活動頁面上的日期全部已經過去：× {@value #PAST_EVENTS_ONLY}（維基百科等參考資料記錄歷史是正常的，不降分）。</li>
 *   <li>名字附近有至少 {@value #ENOUGH_SHOWBIZ_TERMS} 種音樂、演藝詞：× {@value #SHOWBIZ_PAGE}；
 *       完全沒有（例如同名的政治人物、社會新聞）：× {@value #NOT_SHOWBIZ}（只有呼叫端提供這項訊號時才判斷）。</li>
 * </ul>
 * 倍數只放大或縮小原本的分數，分數 0 的頁面不會因此被排進來。
 *
 * <p>搜尋引擎的名次用倍數而不是直接加上 1/(60 + r)：我們的分數大約在 10～60 之間，加上不到 0.02 的值不會改變名次。
 *
 * <p>另外用 {@link #coversEntity} 判斷前幾名裡有沒有「本人」的頁面，沒有的話由 SearchBandCommand 到外部找。
 */
public final class IntentRanker {

    /** 標題含全部實體時的倍數。 */
    public static final double ABOUT_ENTITY = 1.5;

    /** 適合此意圖的網站（且提到全部實體）的倍數。 */
    public static final double FAVORED_SITE = 1.3;

    /** 沒提到全部實體時的倍數。 */
    public static final double MISSING_ENTITY = 0.5;

    /** 搜尋引擎名次加權的強度：第 1 名的倍數是 1 + ENGINE_WEIGHT。 */
    public static final double ENGINE_WEIGHT = 0.5;

    /** 搜尋引擎名次加權的平滑常數（倒數名次融合 RRF 的 k）；越大，前後名次的差距越小。 */
    public static final int ENGINE_K = 5;

    /**
     * 找演唱會時，頁面有近期場次的倍數。設得比「講本人」（1.5 × 長文章較多的命中次數）的影響更大一點，
     * 讓有近期場次的售票資訊能排在只談樂團的長篇專訪前面。
     */
    public static final double UPCOMING_EVENT = 1.5;

    /** 找演唱會時，活動頁面上的日期全部已經過去的倍數。 */
    public static final double PAST_EVENTS_ONLY = 0.6;

    /** 名字附近有足夠多種音樂、演藝詞的倍數。 */
    public static final double SHOWBIZ_PAGE = 1.3;

    /** 名字附近完全沒有音樂、演藝詞的倍數。 */
    public static final double NOT_SHOWBIZ = 0.5;

    static final int ENOUGH_SHOWBIZ_TERMS = 2;

    /** 「名字附近」是前後各幾個字。 */
    private static final int NEARBY_CHARACTERS = 80;

    /** 記錄歷史的參考網站：日期全部在過去是正常的，不因此降分。 */
    private static final List<String> REFERENCE_HOSTS = List.of("wikipedia.org");

    /** 檢查前幾名有沒有本人的頁面。 */
    public static final int COVERAGE_TOP_N = 3;

    /**
     * 標題沒有實體時，每個實體在根頁至少要出現幾次，才算「這頁在講它」。
     * 例如浪人祭的售票頁標題是公司名，但內文有 28 次浪人祭；大港開唱頁的演出名單裡傷心欲絕出現 6 次，只是被列出來。
     */
    static final int MIN_ENTITY_HITS = 10;

    private final SynonymTable synonyms;

    public IntentRanker(SynonymTable synonyms) {
        this.synonyms = synonyms;
    }

    /**
     * 乘上倍數後用容量 k 的 {@link RankHeap} 取前 k 名並重新編號；同分時原本總分高的在前，再依網址。
     * 倍數只看這一頁本身，所以每頁算一次、放進 heap 即可，不必先把全部候選排序。
     * 回傳的 totalScore 是調整後的分數（四捨五入到小數兩位），ownScore、baseScore 與 hits 不變。
     */
    public List<RankedPage> rerank(List<RankedPage> pages, QueryIntent intent, int k) {
        return rerank(pages, intent, k, Map.of());
    }

    /**
     * 同上，另外參考每一頁的訊號（以 RankedPage.url 為鍵；沒有的頁面視為 {@link PageSignals#NONE}）。
     */
    public List<RankedPage> rerank(List<RankedPage> pages, QueryIntent intent, int k, Map<String, PageSignals> signals) {
        RankHeap<Scored> heap = new RankHeap<>(k, BEST_FIRST);
        for (RankedPage page : pages) {
            double multiplier = multiplier(page, intent, signals.getOrDefault(page.url(), PageSignals.NONE));
            heap.insert(new Scored(page, round(page.totalScore() * multiplier)));
        }

        List<Scored> top = heap.getTopK();
        List<RankedPage> result = new ArrayList<>(top.size());
        for (Scored s : top) {
            RankedPage p = s.page();
            result.add(new RankedPage(result.size() + 1, p.url(), p.title(), s.score(), p.ownScore(), p.hits(),
                    p.topChildren(), p.baseScore()));
        }
        return List.copyOf(result);
    }

    /** 這一頁的倍數，沒有額外訊號。 */
    public double multiplier(RankedPage page, QueryIntent intent) {
        return multiplier(page, intent, PageSignals.NONE);
    }

    /** 這一頁的倍數（見類別說明）。 */
    public double multiplier(RankedPage page, QueryIntent intent, PageSignals signals) {
        if (!mentionsAll(page, intent.entities())) {
            return MISSING_ENTITY;
        }
        String host = host(page.url());
        double multiplier = 1.0;
        if (intent.hasEntities() && isAbout(page, intent.entities(), signals)) {
            multiplier *= ABOUT_ENTITY;
        }
        if (intent.intent().favors(host)) {
            multiplier *= FAVORED_SITE;
        }
        multiplier *= engineMultiplier(signals.engineRank());
        if (signals.showbizTerms() != null) {
            multiplier *= signals.showbizTerms() >= ENOUGH_SHOWBIZ_TERMS ? SHOWBIZ_PAGE
                    : signals.showbizTerms() == 0 ? NOT_SHOWBIZ : 1.0;
        }
        if (intent.intent() == SearchIntent.LIVE) {
            if (signals.freshness() == EventDates.Freshness.UPCOMING) {
                multiplier *= UPCOMING_EVENT;
            } else if (signals.freshness() == EventDates.Freshness.PAST_ONLY && !isReference(host)) {
                multiplier *= PAST_EVENTS_ONLY;
            }
        }
        return multiplier;
    }

    /** 搜尋引擎第 r 名的倍數；不是外部搜尋來的頁面（null）為 1。 */
    static double engineMultiplier(Integer engineRank) {
        if (engineRank == null || engineRank < 1) {
            return 1.0;
        }
        return 1.0 + ENGINE_WEIGHT * (ENGINE_K + 1.0) / (ENGINE_K + engineRank);
    }

    private static boolean isReference(String host) {
        if (host == null) {
            return false;
        }
        return REFERENCE_HOSTS.stream().anyMatch(h -> host.equals(h) || host.endsWith("." + h));
    }

    /**
     * 前 {@value #COVERAGE_TOP_N} 名裡是否有本人的頁面：標題含全部實體，或每個實體都出現至少
     * {@value #MIN_ENTITY_HITS} 次。沒有實體時一律算有（沒有特定對象要找）。
     */
    public boolean coversEntity(List<RankedPage> pages, QueryIntent intent) {
        return coversEntity(pages, intent, Map.of());
    }

    /** 同上，另外參考每一頁的訊號（以 RankedPage.url 為鍵）。 */
    public boolean coversEntity(List<RankedPage> pages, QueryIntent intent, Map<String, PageSignals> signals) {
        if (!intent.hasEntities()) {
            return true;
        }
        for (int i = 0; i < Math.min(COVERAGE_TOP_N, pages.size()); i++) {
            RankedPage page = pages.get(i);
            if (isAbout(page, intent.entities(), signals.getOrDefault(page.url(), PageSignals.NONE))) {
                return true;
            }
        }
        return false;
    }

    /**
     * 這頁是在講這些實體：標題含全部實體，或每個實體都出現至少 {@value #MIN_ENTITY_HITS} 次。
     * 標題寫明是別人的頁面（「告五人 - 維基百科」提到周杰倫 15 次）不管出現幾次都不算。
     * 次數只看根頁本身：許多子頁各提到幾次（例如滅火器頁連到的其他樂團都提到草東），加起來不代表這頁在講它。
     */
    private boolean isAbout(RankedPage page, List<Keyword> entities, PageSignals signals) {
        Map<String, Integer> hits = signals.rootHits() == null ? page.hits() : signals.rootHits();
        return titleHasAll(page.title(), entities)
                || (hitsAtLeast(hits, entities, MIN_ENTITY_HITS) && !isNamedAfterSomeoneElse(page.title()));
    }

    private static final Pattern TITLE_SEPARATOR = Pattern.compile("\\s+[-–—|｜]\\s+");

    /** 標題的主體（網站名稱之前）就是已知的樂團或歌手；呼叫前已確定標題不含要找的實體。 */
    private static boolean isNamedAfterSomeoneElse(String title) {
        return title != null && SpellingCorrector.defaults().isKnown(TITLE_SEPARATOR.split(title, 2)[0]);
    }

    /** 文字（標題加正文）是否提到全部實體的任一寫法；用來在加入外部頁面前先過濾。 */
    public boolean textMentionsAll(String title, String bodyText, List<Keyword> entities) {
        String text = TextNormalizer.normalize((title == null ? "" : title) + " " + (bodyText == null ? "" : bodyText));
        for (Keyword entity : entities) {
            if (KeywordCounter.countNonOverlapping(text, synonyms.variants(entity.text())) == 0) {
                return false;
            }
        }
        return true;
    }

    /**
     * 實體（任一寫法）前後 {@value #NEARBY_CHARACTERS} 個字內出現幾種 terms。只看附近：
     * 整頁有沒有「電影」「歌手」說明不了什麼，網站選單和其他新聞標題常有這些詞。
     */
    public int termsNear(String text, List<Keyword> entities, List<String> terms) {
        String normalized = TextNormalizer.normalize(text);
        Set<String> found = new HashSet<>();
        for (Keyword entity : entities) {
            for (String name : synonyms.variants(entity.text())) {
                if (name.isEmpty()) {
                    continue;
                }
                for (int at = normalized.indexOf(name); at >= 0; at = normalized.indexOf(name, at + name.length())) {
                    String nearby = normalized.substring(Math.max(0, at - NEARBY_CHARACTERS),
                            Math.min(normalized.length(), at + name.length() + NEARBY_CHARACTERS));
                    terms.stream().filter(nearby::contains).forEach(found::add);
                }
            }
        }
        return found.size();
    }

    /** 每個實體都在正文或標題出現；命中次數只算正文，靠 JavaScript 產生內容的售票頁常常只有標題有團名。 */
    private boolean mentionsAll(RankedPage page, List<Keyword> entities) {
        return entities.stream().allMatch(entity ->
                page.hits().getOrDefault(entity.text(), 0) > 0 || titleHasAll(page.title(), List.of(entity)));
    }

    private static boolean hitsAtLeast(Map<String, Integer> hits, List<Keyword> entities, int min) {
        for (Keyword entity : entities) {
            if (hits.getOrDefault(entity.text(), 0) < min) {
                return false;
            }
        }
        return true;
    }

    private boolean titleHasAll(String title, List<Keyword> entities) {
        String normalized = TextNormalizer.normalize(title);
        if (normalized.isEmpty()) {
            return false;
        }
        for (Keyword entity : entities) {
            if (KeywordCounter.countNonOverlapping(normalized, synonyms.variants(entity.text())) == 0) {
                return false;
            }
        }
        return true;
    }

    /** 網址的主機名稱（小寫）；格式錯誤時回傳 null。 */
    static String host(String url) {
        try {
            String host = URI.create(url).getHost();
            return host == null ? null : host.toLowerCase(Locale.ROOT);
        } catch (IllegalArgumentException | NullPointerException e) {
            return null;
        }
    }

    private static double round(double value) {
        return Math.round(value * 100) / 100.0;
    }

    private record Scored(RankedPage page, double score) {
    }

    private static final Comparator<Scored> BEST_FIRST = Comparator.comparingDouble(Scored::score).reversed()
            .thenComparing(Comparator.comparingDouble((Scored s) -> s.page().totalScore()).reversed())
            .thenComparing(s -> s.page().url());
}
