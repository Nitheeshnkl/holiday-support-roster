package com.holidayroster.availability;

import com.holidayroster.availability.domain.AvailabilityRecord;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AvailabilityApprovalTest {
    @Test
    void employeeSubmissionStartsPendingAndApprovalMakesItEffective() {
        AvailabilityRecord record = new AvailabilityRecord(
                42L, AvailabilityRecord.Type.UNAVAILABLE,
                LocalDate.of(2027, 1, 5), LocalDate.of(2027, 1, 5),
                "PERSONAL", "Unavailable", Instant.parse("2027-01-01T00:00:00Z"));

        assertEquals(AvailabilityRecord.Status.PENDING, record.getStatus());
        record.approve(Instant.parse("2027-01-01T01:00:00Z"));
        assertEquals(AvailabilityRecord.Status.APPROVED, record.getStatus());
    }

    @Test
    void rejectedAvailabilityCannotBeApprovedAgain() {
        AvailabilityRecord record = new AvailabilityRecord(
                42L, AvailabilityRecord.Type.UNAVAILABLE,
                LocalDate.of(2027, 1, 5), LocalDate.of(2027, 1, 5),
                null, null, Instant.parse("2027-01-01T00:00:00Z"));
        record.reject(Instant.parse("2027-01-01T01:00:00Z"));

        assertThrows(IllegalArgumentException.class,
                () -> record.approve(Instant.parse("2027-01-01T02:00:00Z")));
    }
}
