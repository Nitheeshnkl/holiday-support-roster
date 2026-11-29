package com.holidayroster.replacement.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "assignment_change")
public class AssignmentChange {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "prior_assignment_id", nullable = false)
    private Long priorAssignmentId;
    @Column(name = "new_assignment_id")
    private Long newAssignmentId;
    @Column(name = "replacement_request_id")
    private Long replacementRequestId;
    @Column(name = "change_type", nullable = false, length = 20)
    private String changeType;
    @Column(name = "changed_by_user_account_id", nullable = false)
    private Long changedByUserAccountId;
    @Column(name = "change_reason", nullable = false, length = 1000)
    private String changeReason;
    @Column(name = "effective_roster_version_id", nullable = false)
    private Long effectiveRosterVersionId;
    @Column(name = "changed_at_utc", nullable = false)
    private Instant changedAtUtc;
    @Column(name = "created_at_utc", nullable = false, updatable = false)
    private Instant createdAtUtc;

    protected AssignmentChange() { }

    public AssignmentChange(Long priorAssignmentId, Long newAssignmentId, Long requestId, Long actorId,
                            String reason, Long versionId, Instant now) {
        this(priorAssignmentId, newAssignmentId, requestId, "REPLACEMENT", actorId, reason, versionId, now);
    }

    public AssignmentChange(Long priorAssignmentId, Long newAssignmentId, Long requestId,
                            String changeType, Long actorId, String reason, Long versionId, Instant now) {
        this.priorAssignmentId = priorAssignmentId;
        this.newAssignmentId = newAssignmentId;
        this.replacementRequestId = requestId;
        this.changeType = changeType;
        this.changedByUserAccountId = actorId;
        this.changeReason = reason;
        this.effectiveRosterVersionId = versionId;
        this.changedAtUtc = this.createdAtUtc = now;
    }
}
