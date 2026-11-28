package com.holidayroster.replacement.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.Objects;

@Entity
@Table(name = "standby_vacancy")
public class StandbyVacancy {
    public enum Status { OPEN, RESOLVED }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "replacement_request_id", nullable = false, unique = true)
    private Long replacementRequestId;
    @Column(name = "source_standby_assignment_id", nullable = false)
    private Long sourceStandbyAssignmentId;
    @Column(name = "roster_version_id", nullable = false)
    private Long rosterVersionId;
    @Column(name = "roster_slot_id", nullable = false)
    private Long rosterSlotId;
    @Column(name = "holiday_id", nullable = false)
    private Long holidayId;
    @Column(name = "promoted_employee_id", nullable = false)
    private Long promotedEmployeeId;
    @Enumerated(EnumType.STRING) @Column(name = "vacancy_status", nullable = false, length = 16)
    private Status status = Status.OPEN;
    @Column(name = "resolved_by_user_account_id")
    private Long resolvedByUserAccountId;
    @Column(name = "selected_employee_id")
    private Long selectedEmployeeId;
    @Column(name = "resolution_reason", length = 1000)
    private String resolutionReason;
    @Column(name = "resolved_at_utc")
    private Instant resolvedAtUtc;
    @Column(name = "created_at_utc", nullable = false, updatable = false)
    private Instant createdAtUtc;
    @Version @Column(name = "row_version", nullable = false)
    private long rowVersion;

    protected StandbyVacancy() { }

    public StandbyVacancy(Long requestId, Long sourceStandbyAssignmentId, Long versionId,
            Long slotId, Long holidayId, Long promotedEmployeeId, Instant now) {
        this.replacementRequestId = Objects.requireNonNull(requestId);
        this.sourceStandbyAssignmentId = Objects.requireNonNull(sourceStandbyAssignmentId);
        this.rosterVersionId = Objects.requireNonNull(versionId);
        this.rosterSlotId = Objects.requireNonNull(slotId);
        this.holidayId = Objects.requireNonNull(holidayId);
        this.promotedEmployeeId = Objects.requireNonNull(promotedEmployeeId);
        this.createdAtUtc = Objects.requireNonNull(now);
    }

    public void resolve(Long actorId, Long employeeId, String reason, Instant now) {
        if (status != Status.OPEN) throw new IllegalStateException("Standby vacancy has already been resolved.");
        if (reason == null || reason.isBlank() || reason.trim().length() > 1000) {
            throw new IllegalArgumentException("A resolution reason of at most 1000 characters is required.");
        }
        status = Status.RESOLVED;
        resolvedByUserAccountId = Objects.requireNonNull(actorId);
        selectedEmployeeId = Objects.requireNonNull(employeeId);
        resolutionReason = reason.trim();
        resolvedAtUtc = Objects.requireNonNull(now);
    }

    public Long getId() { return id; }
    public Long getReplacementRequestId() { return replacementRequestId; }
    public Long getSourceStandbyAssignmentId() { return sourceStandbyAssignmentId; }
    public Long getRosterVersionId() { return rosterVersionId; }
    public Long getRosterSlotId() { return rosterSlotId; }
    public Long getHolidayId() { return holidayId; }
    public Long getPromotedEmployeeId() { return promotedEmployeeId; }
    public Status getStatus() { return status; }
    public Long getResolvedByUserAccountId() { return resolvedByUserAccountId; }
    public Long getSelectedEmployeeId() { return selectedEmployeeId; }
    public String getResolutionReason() { return resolutionReason; }
    public Instant getResolvedAtUtc() { return resolvedAtUtc; }
    public Instant getCreatedAtUtc() { return createdAtUtc; }
    public long getRowVersion() { return rowVersion; }
}
