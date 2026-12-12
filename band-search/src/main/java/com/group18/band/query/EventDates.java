package com.group18.band.query;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 從網頁文字中找出日期，判斷頁面上的活動是「近期」還是「已經過去」。負責人：C
 *
 * <p>只認有年份的日期，避免把「3/4 拍」這類文字誤判成日期：
 * <ul>
 *   <li>2026/12/20、2026-12-20、2026.12.20、2026年12月20日</li>
 *   <li>Dec 20, 2026、December 20 2026</li>
 * </ul>
 */
public final class EventDates {

    /** 頁面上的活動時間狀態。 */
    public enum Freshness {
        /** 有今天到 {@value #UPCOMING_DAYS} 天內的日期。 */
        UPCOMING,
        /** 有日期，但全部在今天以前。 */
        PAST_ONLY,
        /** 沒有可辨識的日期，或只有太遠的未來日期。 */
        NONE
    }

    /** 多久以內的未來日期算「近期」；太遠的多半是版權年份或誤判。 */
    static final int UPCOMING_DAYS = 365;

    /** 年份合理範圍，排除電話號碼、編號等數字。 */
    private static final int MIN_YEAR = 1990;
    private static final int MAX_YEAR = 2100;

    private static final Pattern NUMERIC = Pattern.compile(
            "(?<!\\d)((?:19|20)\\d{2})\\s*(?:[./\\-]|年)\\s*(\\d{1,2})\\s*(?:[./\\-]|月)\\s*(\\d{1,2})(?!\\d)");

    private static final Pattern ENGLISH = Pattern.compile(
            "\\b(jan|feb|mar|apr|may|jun|jul|aug|sep|sept|oct|nov|dec)[a-z]*\\.?\\s+(\\d{1,2})(?:st|nd|rd|th)?,?\\s+"
                    + "((?:19|20)\\d{2})\\b");

    private static final Map<String, Integer> MONTHS = Map.ofEntries(
            Map.entry("jan", 1), Map.entry("feb", 2), Map.entry("mar", 3), Map.entry("apr", 4), Map.entry("may", 5),
            Map.entry("jun", 6), Map.entry("jul", 7), Map.entry("aug", 8), Map.entry("sep", 9), Map.entry("sept", 9),
            Map.entry("oct", 10), Map.entry("nov", 11), Map.entry("dec", 12));

    private EventDates() {
    }

    /** 文字中所有可辨識的日期（依出現順序，可能重複）；不存在的日期（例如 2 月 30 日）略過。 */
    public static List<LocalDate> find(String text) {
        List<LocalDate> dates = new ArrayList<>();
        if (text == null || text.isEmpty()) {
            return dates;
        }
        Matcher numeric = NUMERIC.matcher(text);
        while (numeric.find()) {
            add(dates, Integer.parseInt(numeric.group(1)), Integer.parseInt(numeric.group(2)),
                    Integer.parseInt(numeric.group(3)));
        }
        Matcher english = ENGLISH.matcher(text.toLowerCase(Locale.ROOT));
        while (english.find()) {
            add(dates, Integer.parseInt(english.group(3)), MONTHS.get(english.group(1)),
                    Integer.parseInt(english.group(2)));
        }
        return dates;
    }

    /** 依今天判斷頁面上的活動是近期、已經過去，還是看不出來。 */
    public static Freshness assess(String text, LocalDate today) {
        boolean anyPast = false;
        LocalDate horizon = today.plusDays(UPCOMING_DAYS);
        for (LocalDate date : find(text)) {
            if (date.isBefore(today)) {
                anyPast = true;
            } else if (!date.isAfter(horizon)) {
                return Freshness.UPCOMING;
            }
        }
        return anyPast ? Freshness.PAST_ONLY : Freshness.NONE;
    }

    private static void add(List<LocalDate> dates, int year, int month, int day) {
        if (year < MIN_YEAR || year > MAX_YEAR) {
            return;
        }
        try {
            dates.add(LocalDate.of(year, month, day));
        } catch (DateTimeException e) {
            // 不存在的日期，例如 2026/13/40
        }
    }
}
