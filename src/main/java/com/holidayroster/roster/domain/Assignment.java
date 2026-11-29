package com.holidayroster.roster.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "assignment")
public class Assignment {
    public enum Origin { AUTO, MANUAL, REPLACEMENT }
    public enum Status { PROPOSED, PUBLISHED, CURRENT, REPLACED, CANCELLED }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "roster_slot_id", nullable = false)
    private Long rosterSlotId;
    @Column(name = "roster_version_id", nullable = false)
    private Long rosterVersionId;
    @Column(name = "holiday_id", nullable = false)
    private Long holidayId;
    @Column(name = "employee_id", nullable = false)
    private Long employeeId;
    @Enumerated(EnumType.STRING) @Column(name = "assignment_origin", nullable = false, length = 16)
    private Origin origin;
    @Enumerated(EnumType.STRING) @Column(name = "assignment_status", nullable = false, length = 20)
    private Status status;
    @Column(name = "assigned_by_user_account_id")
    private Long assignedByUserAccountId;
    @Column(name = "generation_run_id")
    private Long generationRunId;
    @Column(name = "source_assignment_id")
    private Long sourceAssignmentId;
    @Column(name = "assignment_reason", length = 1000)
    private String reason;
    @Column(name = "created_at_utc", nullable = false, updatable = false)
    private Instant createdAtUtc;
    @Column(name = "updated_at_utc", nullable = false)
    private Instant updatedAtUtc;

    protected Assignment() { }

    public Assignment(Long slotId, Long versionId, Long holidayId, Long employeeId,
                      Origin origin, Long actorId, Long runId, String reason, Instant now) {
        this(slotId, versionId, holidayId, employeeId, origin, actorId, runId, null, reason, now);
    }

    public Assignment(Long slotId, Long versionId, Long holidayId, Long employeeId,
                      Origin origin, Long actorId, Long runId, Long sourceAssignmentId,
                      String reason, Instant now) {
        rosterSlotId = slotId;
        rosterVersionId = versionId;
        this.holidayId = holidayId;
        this.employeeId = employeeId;
        this.origin = origin;
        status = Status.PROPOSED;
        assignedByUserAccountId = actorId;
        generationRunId = runId;
        this.sourceAssignmentId = sourceAssignmentId;
        this.reason = reason;
        createdAtUtc = updatedAtUtc = now;
    }

    public Assignment revisionCopy(Long slotId, Long versionId, Long actorId, Instant now) {
        Long attributedActor = origin == Origin.AUTO ? null : actorId;
        Long sourceRunId = origin == Origin.AUTO ? generationRunId : null;
        Assignment copy = new Assignment(slotId, versionId, holidayId, employeeId, origin, attributedActor,
                sourceRunId, id, reason, now);
        copy.publish(now);
        return copy;
    }

    public Assignment draftRevisionCopy(Long slotId, Long versionId, Long actorId, Instant now) {
        Long attributedActor = origin == Origin.AUTO ? null : actorId;
        Long sourceRunId = origin == Origin.AUTO ? generationRunId : null;
        return new Assignment(slotId, versionId, holidayId, employeeId, origin, attributedActor,
                sourceRunId, id, reason, now);
    }

    public void publish(Instant now) {
        if (status != Status.PROPOSED) throw new IllegalStateException("Only proposed assignments can be published.");
        status = Status.PUBLISHED;
        updatedAtUtc = now;
    }

    public void updateDraftEmployee(Long employeeId, Long actorId, String reason, Instant now) {
        if (status != Status.PROPOSED || reason == null || reason.isBlank() || reason.length() > 1000) {
            throw new IllegalStateException("Only a proposed assignment can be changed with a reason.");
        }
        this.employeeId = employeeId;
        this.origin = Origin.MANUAL;
        this.assignedByUserAccountId = actorId;
        this.reason = reason.trim();
        this.generationRunId = null;
        updatedAtUtc = now;
    }

    public void cancelDraft(String reason, Instant now) {
        if (status != Status.PROPOSED || reason == null || reason.isBlank() || reason.length() > 1000) {
            throw new IllegalStateException("Only a proposed assignment can be cancelled with a reason.");
        }
        status = Status.CANCELLED;
        this.reason = reason;
        updatedAtUtc = now;
    }

    public Long getId() { return id; }
    public Long getRosterSlotId() { return rosterSlotId; }
    public Long getRosterVersionId() { return rosterVersionId; }
    public Long getHolidayId() { return holidayId; }
    public Long getEmployeeId() { return employeeId; }
    public Long getSourceAssignmentId() { return sourceAssignmentId; }
    public Origin getOrigin() { return origin; }
    public Status getStatus() { return status; }
    public String getReason() { return reason; }
    public Long getGenerationRunId() { return generationRunId; }
    public Long getAssignedByUserAccountId() { return assignedByUserAccountId; }
}
