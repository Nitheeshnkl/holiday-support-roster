package com.holidayroster.organization;

import static org.assertj.core.api.Assertions.assertThat;

import com.holidayroster.organization.application.OrganizationBusinessDatePolicy;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

class OrganizationBusinessDatePolicyTest {
    @Test
    void derivesBusinessDateUsingOrganizationZoneAcrossUtcMidnight() {
        Clock clock = Clock.fixed(Instant.parse("2026-01-01T11:30:00Z"), ZoneId.of("UTC"));
        OrganizationBusinessDatePolicy policy = OrganizationBusinessDatePolicy.fixedForTest(
                clock, ZoneId.of("Pacific/Kiritimati"));

        assertThat(policy.today()).isEqualTo(LocalDate.of(2026, 1, 2));
        assertThat(policy.dateAt(Instant.parse("2026-01-01T11:30:00Z")))
                .isEqualTo(LocalDate.of(2026, 1, 2));
    }
}
