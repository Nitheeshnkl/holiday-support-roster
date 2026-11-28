package com.holidayroster.replacement.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "replacement_request")
public class ReplacementRequest {
    public enum Status { SUBMITTED, AWAITING_MANAGER_DECISION, APPROVED, REJECTED, UNRESOLVED_STAFFING_GAP, CANCELLED }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "request_code", nullable = false, length = 40)
    private String requestCode;
    @Column(name = "original_assignment_id", nullable = false)
    private Long originalAssignmentId;
    @Column(name = "requester_user_account_id", nullable = false)
    private Long requesterUserAccountId;
    @Column(name = "requested_for_employee_id", nullable = false)
    private Long requestedForEmployeeId;
    @Column(name = "suggested_standby_assignment_id")
    private Long suggestedStandbyAssignmentId;
    @Column(name = "selected_replacement_employee_id")
    private Long selectedReplacementEmployeeId;
    @Column(name = "request_reason", nullable = false, length = 1000)
    private String requestReason;
    @Column(name = "request_status", nullable = false, length = 28)
    private String requestStatus;
    @Column(name = "submitted_at_utc", nullable = false)
    private Instant submittedAtUtc;
    @Column(name = "resolved_at_utc")
    private Instant resolvedAtUtc;
    @Column(name = "idempotency_key", nullable = false, length = 128)
    private String idempotencyKey;
    @Column(name = "request_fingerprint", length = 64)
    private String requestFingerprint;
    @Version @Column(name = "row_version", nullable = false)
    private long rowVersion;
    @Column(name = "created_at_utc", nullable = false, updatable = false)
    private Instant createdAtUtc;
    @Column(name = "updated_at_utc", nullable = false)
    private Instant updatedAtUtc;

    protected ReplacementRequest() { }

    public ReplacementRequest(Long assignmentId, Long requesterId, Long requestedForEmployeeId,
                              Long standbyAssignmentId, String reason, Status status,
                              String idempotencyKey, String requestFingerprint, Instant now) {
        this.requestCode = "RQ-" + UUID.randomUUID().toString().replace("-", "").substring(0, 20).toUpperCase();
        this.originalAssignmentId = assignmentId;
        this.requesterUserAccountId = requesterId;
        this.requestedForEmployeeId = requestedForEmployeeId;
        this.suggestedStandbyAssignmentId = standbyAssignmentId;
        this.requestReason = reason;
        this.requestStatus = status.name();
        this.idempotencyKey = idempotencyKey;
        this.requestFingerprint = requestFingerprint;
        this.submittedAtUtc = now;
        this.createdAtUtc = this.updatedAtUtc = now;
    }

    public void assignRequestCode(String requestCode) { this.requestCode = requestCode; }
    public void decide(Status status, Long replacementEmployeeId, Instant now) {
        this.requestStatus = status.name();
        this.selectedReplacementEmployeeId = replacementEmployeeId;
        this.resolvedAtUtc = now;
        this.updatedAtUtc = now;
    }
    public Long getId() { return id; }
    public String getRequestCode() { return requestCode; }
    public Long getOriginalAssignmentId() { return originalAssignmentId; }
    public Long getRequesterUserAccountId() { return requesterUserAccountId; }
    public Long getRequestedForEmployeeId() { return requestedForEmployeeId; }
    public Long getSuggestedStandbyAssignmentId() { return suggestedStandbyAssignmentId; }
    public Long getSelectedReplacementEmployeeId() { return selectedReplacementEmployeeId; }
    public String getRequestReason() { return requestReason; }
    public Status getStatus() { return Status.valueOf(requestStatus); }
    public Instant getSubmittedAtUtc() { return submittedAtUtc; }
    public Instant getResolvedAtUtc() { return resolvedAtUtc; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getRequestFingerprint() { return requestFingerprint; }
    public long getRowVersion() { return rowVersion; }
}
