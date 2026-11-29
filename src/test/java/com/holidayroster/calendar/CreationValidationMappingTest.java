package com.holidayroster.calendar;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.holidayroster.audit.infrastructure.AuditEventRepository;
import com.holidayroster.availability.application.AvailabilityGrantService;
import com.holidayroster.availability.application.AvailabilityService;
import com.holidayroster.availability.domain.AvailabilityRecord;
import com.holidayroster.availability.infrastructure.AvailabilityRepository;
import com.holidayroster.calendar.application.CalendarService;
import com.holidayroster.calendar.infrastructure.HolidayRepository;
import com.holidayroster.organization.application.OrganizationService;
import com.holidayroster.organization.infrastructure.EmployeeRepository;
import com.holidayroster.organization.infrastructure.UserAccountRepository;
import com.holidayroster.shared.security.OrganizationAuthorization;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

class CreationValidationMappingTest {
    private static final Instant NOW = Instant.parse("2026-11-28T00:00:00Z");

    @Test
    void invalidHolidayDutyWindowBecomesBusinessValidationError() {
        HolidayRepository holidays = mock(HolidayRepository.class);
        EmployeeRepository employees = mock(EmployeeRepository.class);
        when(employees.countActiveRotationEligibleOn(LocalDate.of(2027, 1, 1))).thenReturn(2L);
        when(holidays.existsByHolidayDateAndIdNot(LocalDate.of(2027, 1, 1), -1L)).thenReturn(false);
        CalendarService service = new CalendarService(holidays, employees,
                new OrganizationAuthorization(), Clock.fixed(NOW, ZoneOffset.UTC));
        var administrator = authenticated("CALENDAR.MANAGE", "SCOPE:ORG");

        assertThrows(OrganizationService.OrganizationValidationException.class,
                () -> service.create("Holiday", LocalDate.of(2027, 1, 1), 1, 0,
                        LocalDateTime.of(2027, 1, 1, 18, 0),
                        LocalDateTime.of(2027, 1, 1, 9, 0), administrator));
        verify(holidays, never()).save(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void invalidAvailabilityIntervalBecomesBusinessValidationError() {
        AvailabilityRepository records = mock(AvailabilityRepository.class);
        AvailabilityService service = new AvailabilityService(records,
                mock(UserAccountRepository.class), mock(AuditEventRepository.class),
                mock(AvailabilityGrantService.class), new OrganizationAuthorization(),
                Clock.fixed(NOW, ZoneOffset.UTC));
        var employee = authenticated("AVAILABILITY.MANAGE_OWN", "SCOPE:OWN:42");

        assertThrows(OrganizationService.OrganizationValidationException.class,
                () -> service.create(null, AvailabilityRecord.Type.UNAVAILABLE,
                        LocalDate.of(2027, 1, 2), LocalDate.of(2027, 1, 1),
                        null, null, employee));
        verify(records, never()).save(org.mockito.ArgumentMatchers.any());
    }

    private static UsernamePasswordAuthenticationToken authenticated(String... authorities) {
        return UsernamePasswordAuthenticationToken.authenticated("test-user", "",
                java.util.Arrays.stream(authorities).map(SimpleGrantedAuthority::new).toList());
    }
}
