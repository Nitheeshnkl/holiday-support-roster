package com.holidayroster.replacement.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "standby_activation")
public class StandbyActivation {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "standby_assignment_id", nullable = false)
    private Long standbyAssignmentId;
    @Column(name = "primary_assignment_id", nullable = false)
    private Long primaryAssignmentId;
    @Column(name = "activated_for_employee_id", nullable = false)
    private Long activatedForEmployeeId;
    @Column(name = "activation_status", nullable = false, length = 20)
    private String activationStatus;
    @Column(name = "activated_by_user_account_id", nullable = false)
    private Long activatedByUserAccountId;
    @Column(name = "activation_reason", nullable = false, length = 1000)
    private String activationReason;
    @Column(name = "activated_at_utc", nullable = false)
    private Instant activatedAtUtc;
    @Column(name = "created_at_utc", nullable = false, updatable = false)
    private Instant createdAtUtc;

    protected StandbyActivation() { }

    public StandbyActivation(Long standbyAssignmentId, Long primaryAssignmentId, Long employeeId,
                             Long actorId, String reason, Instant now) {
        this.standbyAssignmentId = standbyAssignmentId;
        this.primaryAssignmentId = primaryAssignmentId;
        this.activatedForEmployeeId = employeeId;
        this.activationStatus = "ACTIVATED";
        this.activatedByUserAccountId = actorId;
        this.activationReason = reason;
        this.activatedAtUtc = this.createdAtUtc = now;
    }

    public Long getId() { return id; }
    public Long getStandbyAssignmentId() { return standbyAssignmentId; }
    public Long getPrimaryAssignmentId() { return primaryAssignmentId; }
    public Long getActivatedForEmployeeId() { return activatedForEmployeeId; }
    public Long getActivatedByUserAccountId() { return activatedByUserAccountId; }
    public Instant getActivatedAtUtc() { return activatedAtUtc; }
    public String getStatus() { return activationStatus; }
}
