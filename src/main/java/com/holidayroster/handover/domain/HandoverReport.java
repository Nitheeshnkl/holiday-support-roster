package com.holidayroster.handover.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

@Entity
@Table(name = "handover_report")
public class HandoverReport {
    public enum Status { DRAFT, SUBMITTED, ARCHIVED }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "assignment_id", nullable = false)
    private Long assignmentId;
    @Column(name = "author_user_account_id", nullable = false)
    private Long authorUserAccountId;
    @Enumerated(EnumType.STRING) @Column(name = "report_status", nullable = false, length = 16)
    private Status status;
    @Column(nullable = false, length = 1000)
    private String summary;
    @Column(name = "supersedes_handover_report_id")
    private Long supersedesHandoverReportId;
    @Column(name = "submitted_at_utc", nullable = false)
    private LocalDateTime submittedAtUtc;
    @Column(name = "created_at_utc", nullable = false, updatable = false)
    private LocalDateTime createdAtUtc;
    @Column(name = "updated_at_utc", nullable = false)
    private LocalDateTime updatedAtUtc;

    protected HandoverReport() { }

    public HandoverReport(Long assignmentId, Long authorId, String summary, Long supersedesId,
                          LocalDateTime now) {
        if (summary == null || summary.isBlank() || summary.length() > 1000) {
            throw new IllegalArgumentException("A handover summary of 1 to 1000 characters is required.");
        }
        this.assignmentId = assignmentId;
        authorUserAccountId = authorId;
        this.summary = summary.trim();
        supersedesHandoverReportId = supersedesId;
        status = Status.SUBMITTED;
        submittedAtUtc = createdAtUtc = updatedAtUtc = now;
    }

    public Long getId() { return id; }
    public Long getAssignmentId() { return assignmentId; }
    public Long getAuthorUserAccountId() { return authorUserAccountId; }
    public Status getStatus() { return status; }
    public String getSummary() { return summary; }
    public Long getSupersedesHandoverReportId() { return supersedesHandoverReportId; }
    public LocalDateTime getSubmittedAtUtc() { return submittedAtUtc; }
    public LocalDateTime getCreatedAtUtc() { return createdAtUtc; }
}
