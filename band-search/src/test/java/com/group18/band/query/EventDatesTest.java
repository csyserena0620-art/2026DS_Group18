package com.group18.band.query;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class EventDatesTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 9);

    @Test
    void findsNumericChineseAndEnglishDatesWithAYear() {
        String text = "首演 2026/12/20（六），加場 2027-01-03，舊場次 2025.08.15，"
                + "台北場 2027年2月14日，Tour starts Dec 31, 2026 and ends March 1st 2027";

        assertThat(EventDates.find(text)).containsExactlyInAnyOrder(
                LocalDate.of(2026, 12, 20), LocalDate.of(2027, 1, 3), LocalDate.of(2025, 8, 15),
                LocalDate.of(2027, 2, 14), LocalDate.of(2026, 12, 31), LocalDate.of(2027, 3, 1));
    }

    @Test
    void ignoresDatesWithoutAYearImpossibleDatesAndOtherNumbers() {
        String text = "3/4 拍、12/20、2026/13/40、2026/02/30、電話 02-2345-6789、編號 12026-01-01";

        assertThat(EventDates.find(text)).isEmpty();
        assertThat(EventDates.find(null)).isEmpty();
    }

    @Test
    void upcomingWhenAnyDateIsWithinAYear() {
        assertThat(EventDates.assess("2025/05/01 與 2027/01/10", TODAY)).isEqualTo(EventDates.Freshness.UPCOMING);
        assertThat(EventDates.assess("今天 2026/12/09 開演", TODAY)).isEqualTo(EventDates.Freshness.UPCOMING);
    }

    @Test
    void pastOnlyWhenEveryDateHasPassed() {
        assertThat(EventDates.assess("2024/05/01、2026/12/08", TODAY)).isEqualTo(EventDates.Freshness.PAST_ONLY);
    }

    @Test
    void noneWithoutDatesOrWithOnlyFarFutureDates() {
        assertThat(EventDates.assess("沒有日期", TODAY)).isEqualTo(EventDates.Freshness.NONE);
        assertThat(EventDates.assess("© 2099/01/01", TODAY)).isEqualTo(EventDates.Freshness.NONE);
    }
}
