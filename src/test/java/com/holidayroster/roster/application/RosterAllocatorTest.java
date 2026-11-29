package com.holidayroster.roster.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.holidayroster.calendar.domain.Holiday;
import com.holidayroster.organization.domain.Employee;
import com.holidayroster.roster.domain.RosterSlot;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class RosterAllocatorTest {
    private static final LocalDate DATE = LocalDate.of(2026, 12, 25);

    @Test
    void primaryFairnessIsAppliedWhileStandbyDoesNotEarnPrimaryCredit() {
        Employee lowerCredit = employee(1L, "A-001");
        Employee higherCredit = employee(2L, "A-002");
        Holiday holiday = holiday(10L);
        RosterService.SlotWork primary = work(holiday, slot(1L, RosterSlot.Type.PRIMARY, 1),
                candidate(lowerCredit, 100L, 0), candidate(higherCredit, 100L, 5));
        RosterService.SlotWork standby = work(holiday, slot(2L, RosterSlot.Type.STANDBY, 1),
                candidate(lowerCredit, 100L, 0), candidate(higherCredit, 100L, 5));

        var allocator = new RosterService.Allocator(List.of(primary, standby),
                Map.of(1L, 0L, 2L, 5L), Map.of(), DATE, "fingerprint");

        RosterService.Candidate[] result = allocator.solve();

        assertThat(result[0].employee().getId()).isEqualTo(1L);
        assertThat(result[1].employee().getId()).isEqualTo(2L);
    }

    @Test
    void sameTeamPairingBreaksTiesOnlyAfterEqualGlobalFairness() {
        Employee first = employee(1L, "A-001");
        Employee second = employee(2L, "A-002");
        Employee third = employee(3L, "B-001");
        Employee fourth = employee(4L, "B-002");
        Holiday holiday = holiday(10L);
        List<RosterService.Candidate> candidates = List.of(
                candidate(first, 100L, 0), candidate(second, 100L, 0),
                candidate(third, 200L, 0), candidate(fourth, 200L, 0));
        var allocator = new RosterService.Allocator(List.of(
                work(holiday, slot(1L, RosterSlot.Type.PRIMARY, 1), candidates),
                work(holiday, slot(2L, RosterSlot.Type.PRIMARY, 2), candidates)),
                Map.of(1L, 0L, 2L, 0L, 3L, 0L, 4L, 0L), Map.of(), DATE, "fingerprint");

        RosterService.Candidate[] result = allocator.solve();

        assertThat(result[0].teamId()).isNotNull().isEqualTo(result[1].teamId());
    }

    private static Employee employee(Long id, String code) {
        Employee employee = mock(Employee.class);
        when(employee.getId()).thenReturn(id);
        when(employee.getEmployeeCode()).thenReturn(code);
        return employee;
    }

    private static Holiday holiday(Long id) {
        Holiday holiday = mock(Holiday.class);
        when(holiday.getId()).thenReturn(id);
        when(holiday.getHolidayDate()).thenReturn(DATE);
        return holiday;
    }

    private static RosterSlot slot(Long id, RosterSlot.Type type, int number) {
        RosterSlot slot = mock(RosterSlot.class);
        when(slot.getId()).thenReturn(id);
        when(slot.getSlotType()).thenReturn(type);
        when(slot.getSlotNumber()).thenReturn(number);
        return slot;
    }

    private static RosterService.Candidate candidate(Employee employee, Long teamId, long credits) {
        return new RosterService.Candidate(employee, teamId, credits, null);
    }

    private static RosterService.SlotWork work(Holiday holiday, RosterSlot slot,
                                                RosterService.Candidate... candidates) {
        return work(holiday, slot, List.of(candidates));
    }

    private static RosterService.SlotWork work(Holiday holiday, RosterSlot slot,
                                                List<RosterService.Candidate> candidates) {
        return new RosterService.SlotWork(slot, holiday, candidates);
    }
}
