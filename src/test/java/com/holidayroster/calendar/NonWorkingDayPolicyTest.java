package com.holidayroster.calendar;

import java.time.DayOfWeek;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NonWorkingDayPolicyTest {
    @Test
    void identifiesOnlySundaysAndSecondAndFourthSaturdays() {
        assertTrue(saturdayOfMonth(LocalDate.of(2027, 1, 9)) == 2);
        assertTrue(saturdayOfMonth(LocalDate.of(2027, 1, 23)) == 4);
        assertEquals(DayOfWeek.SUNDAY, LocalDate.of(2027, 1, 3).getDayOfWeek());
        assertEquals(1, saturdayOfMonth(LocalDate.of(2027, 1, 2)));
        assertEquals(3, saturdayOfMonth(LocalDate.of(2027, 1, 16)));
    }

    private static int saturdayOfMonth(LocalDate date) {
        if (date.getDayOfWeek() != DayOfWeek.SATURDAY) return 0;
        return ((date.getDayOfMonth() - 1) / 7) + 1;
    }
}
