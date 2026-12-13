package com.holidayroster.calendar;

import com.holidayroster.calendar.application.RecurringHolidayPolicy;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RecurringHolidayPolicyTest {
    @Test
    void enforcesSundayAndSecondAndFourthSaturdayPolicy() {
        assertThat(RecurringHolidayPolicy.isRecurringHoliday(LocalDate.of(2026, 12, 6))).isTrue();
        assertThat(RecurringHolidayPolicy.isRecurringHoliday(LocalDate.of(2026, 12, 12))).isTrue();
        assertThat(RecurringHolidayPolicy.isRecurringHoliday(LocalDate.of(2026, 12, 13))).isTrue();
        assertThat(RecurringHolidayPolicy.isRecurringHoliday(LocalDate.of(2026, 12, 19))).isFalse();
        assertThat(RecurringHolidayPolicy.isRecurringHoliday(LocalDate.of(2026, 12, 26))).isTrue();
        assertThat(RecurringHolidayPolicy.isRecurringHoliday(LocalDate.of(2026, 12, 27))).isTrue();
        assertThat(RecurringHolidayPolicy.isRecurringHoliday(LocalDate.of(2026, 12, 5))).isFalse();
        assertThat(RecurringHolidayPolicy.isRecurringHoliday(LocalDate.of(2026, 12, 19))).isFalse();
    }

    @Test
    void identifiesSecondAndFourthSaturdaysAcrossMonthBoundaries() {
        assertThat(RecurringHolidayPolicy.isRecurringHoliday(LocalDate.of(2026, 11, 14))).isTrue();
        assertThat(RecurringHolidayPolicy.isRecurringHoliday(LocalDate.of(2026, 11, 28))).isTrue();
        assertThat(RecurringHolidayPolicy.isRecurringHoliday(LocalDate.of(2027, 1, 9))).isTrue();
        assertThat(RecurringHolidayPolicy.isRecurringHoliday(LocalDate.of(2027, 1, 23))).isTrue();
    }

    @Test
    void excludesFirstThirdAndFifthSaturdaysAcrossMonthAndYearBoundaries() {
        // Year boundary Dec 2026 -> Jan 2027 (Jan 2027 has 5 Saturdays: 2, 9, 16, 23, 30)
        assertThat(RecurringHolidayPolicy.isRecurringHoliday(LocalDate.of(2026, 12, 26))).isTrue();  // 4th Sat
        assertThat(RecurringHolidayPolicy.isRecurringHoliday(LocalDate.of(2026, 12, 27))).isTrue();  // Sun
        assertThat(RecurringHolidayPolicy.isRecurringHoliday(LocalDate.of(2027, 1, 2))).isFalse();   // 1st Sat
        assertThat(RecurringHolidayPolicy.isRecurringHoliday(LocalDate.of(2027, 1, 3))).isTrue();    // Sun
        assertThat(RecurringHolidayPolicy.isRecurringHoliday(LocalDate.of(2027, 1, 9))).isTrue();    // 2nd Sat
        assertThat(RecurringHolidayPolicy.isRecurringHoliday(LocalDate.of(2027, 1, 16))).isFalse();  // 3rd Sat
        assertThat(RecurringHolidayPolicy.isRecurringHoliday(LocalDate.of(2027, 1, 23))).isTrue();   // 4th Sat
        assertThat(RecurringHolidayPolicy.isRecurringHoliday(LocalDate.of(2027, 1, 30))).isFalse();  // 5th Sat
        assertThat(RecurringHolidayPolicy.isRecurringHoliday(LocalDate.of(2027, 1, 31))).isTrue();   // Sun
        assertThat(RecurringHolidayPolicy.classification(LocalDate.of(2027, 1, 30))).isEqualTo("WORKING_DAY");
    }
}
