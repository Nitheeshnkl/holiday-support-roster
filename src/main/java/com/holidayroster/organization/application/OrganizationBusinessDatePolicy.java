package com.holidayroster.organization.application;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Objects;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/** Single source of organization-local business dates; persisted instants remain UTC. */
@Component
public class OrganizationBusinessDatePolicy {
    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final ZoneId fixedZone;
    private final Environment environment;

    @Autowired
    public OrganizationBusinessDatePolicy(JdbcTemplate jdbc, Clock clock, Environment environment) {
        this(jdbc, clock, null, environment);
    }

    private OrganizationBusinessDatePolicy(JdbcTemplate jdbc, Clock clock, ZoneId fixedZone,
            Environment environment) {
        this.jdbc = jdbc;
        this.clock = Objects.requireNonNull(clock);
        this.fixedZone = fixedZone;
        this.environment = environment;
    }

    public static OrganizationBusinessDatePolicy fixedForTest(Clock clock, ZoneId zone) {
        return new OrganizationBusinessDatePolicy(null, clock, Objects.requireNonNull(zone), null);
    }

    public ZoneId zone() {
        if (fixedZone != null) return fixedZone;
        String zoneId = jdbc.query("""
                select timezone_id from organisation_setting where id = 1
                """, result -> result.next() ? result.getString(1) : null);
        if ((zoneId == null || zoneId.isBlank()) && environment != null) {
            zoneId = environment.getProperty("app.organization.timezone");
        }
        if (zoneId == null || zoneId.isBlank()) {
            throw new OrganizationService.InvalidOrganizationState(
                    "Organization timezone must be configured before business-date operations.");
        }
        try {
            return ZoneId.of(zoneId);
        } catch (RuntimeException exception) {
            throw new OrganizationService.InvalidOrganizationState(
                    "Configured organization timezone is not a valid IANA timezone identifier.");
        }
    }

    public LocalDate today() {
        return LocalDate.now(clock.withZone(zone()));
    }

    public LocalDate dateAt(Instant instant) {
        return Objects.requireNonNull(instant).atZone(zone()).toLocalDate();
    }
}
