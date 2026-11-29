package com.holidayroster.replacement.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "replacement_decision")
public class ReplacementDecision {
    public enum Value { APPROVED, REJECTED }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "replacement_request_id", nullable = false)
    private Long replacementRequestId;
    @Column(nullable = false, length = 12)
    private String decision;
    @Column(name = "approver_user_account_id", nullable = false)
    private Long approverUserAccountId;
    @Column(name = "authority_grant_id", nullable = false)
    private Long authorityGrantId;
    @Column(name = "selected_replacement_employee_id")
    private Long selectedReplacementEmployeeId;
    @Column(name = "decision_reason", nullable = false, length = 1000)
    private String decisionReason;
    @Column(name = "validation_result", nullable = false, length = 1000)
    private String validationResult;
    @Column(name = "roster_version_id_at_decision", nullable = false)
    private Long rosterVersionIdAtDecision;
    @Column(name = "idempotency_key", nullable = false, length = 128)
    private String idempotencyKey;
    @Column(name = "decision_fingerprint", length = 64)
    private String decisionFingerprint;
    @Column(name = "decided_at_utc", nullable = false)
    private Instant decidedAtUtc;
    @Column(name = "created_at_utc", nullable = false, updatable = false)
    private Instant createdAtUtc;

    protected ReplacementDecision() { }

    public ReplacementDecision(Long requestId, Value decision, Long approverId, Long grantId,
                              Long replacementEmployeeId, String reason, String validationResult,
                              Long versionId, String idempotencyKey, String decisionFingerprint, Instant now) {
        this.replacementRequestId = requestId;
        this.decision = decision.name();
        this.approverUserAccountId = approverId;
        this.authorityGrantId = grantId;
        this.selectedReplacementEmployeeId = replacementEmployeeId;
        this.decisionReason = reason;
        this.validationResult = validationResult;
        this.rosterVersionIdAtDecision = versionId;
        this.idempotencyKey = idempotencyKey;
        this.decisionFingerprint = decisionFingerprint;
        this.decidedAtUtc = this.createdAtUtc = now;
    }

    public Long getId() { return id; }
    public Long getReplacementRequestId() { return replacementRequestId; }
    public Value getDecision() { return Value.valueOf(decision); }
    public Long getApproverUserAccountId() { return approverUserAccountId; }
    public Long getAuthorityGrantId() { return authorityGrantId; }
    public Long getSelectedReplacementEmployeeId() { return selectedReplacementEmployeeId; }
    public String getDecisionReason() { return decisionReason; }
    public String getValidationResult() { return validationResult; }
    public Long getRosterVersionIdAtDecision() { return rosterVersionIdAtDecision; }
    public String getDecisionFingerprint() { return decisionFingerprint; }
    public Instant getDecidedAtUtc() { return decidedAtUtc; }
}
