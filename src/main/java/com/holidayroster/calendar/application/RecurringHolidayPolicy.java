package com.holidayroster.calendar.application;

import java.time.DayOfWeek;
import java.time.LocalDate;

/** Organization-level default non-working-day policy. */
public final class RecurringHolidayPolicy {
    private RecurringHolidayPolicy() {}

    public static boolean isRecurringHoliday(LocalDate date) {
        if (date == null) return false;
        if (date.getDayOfWeek() == DayOfWeek.SUNDAY) return true;
        if (date.getDayOfWeek() != DayOfWeek.SATURDAY) return false;
        int saturdayOrdinal = ((date.getDayOfMonth() - 1) / 7) + 1;
        return saturdayOrdinal == 2 || saturdayOrdinal == 4;
    }

    public static String classification(LocalDate date) {
        if (date == null) return "UNKNOWN";
        if (!isRecurringHoliday(date)) return "WORKING_DAY";
        if (date.getDayOfWeek() == DayOfWeek.SUNDAY) return "SUNDAY_RECURRING";
        int saturdayOrdinal = ((date.getDayOfMonth() - 1) / 7) + 1;
        return saturdayOrdinal == 2 ? "SECOND_SATURDAY_RECURRING" : "FOURTH_SATURDAY_RECURRING";
    }

    public static String displayName(LocalDate date) {
        return switch (classification(date)) {
            case "SUNDAY_RECURRING" -> "Sunday";
            case "SECOND_SATURDAY_RECURRING" -> "Second Saturday";
            case "FOURTH_SATURDAY_RECURRING" -> "Fourth Saturday";
            default -> "Recurring Holiday";
        };
    }
}
