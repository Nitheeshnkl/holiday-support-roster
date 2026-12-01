package com.holidayroster.roster.domain;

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

@Entity
@Table(name = "roster_version")
public class RosterVersion {
    public enum Status { DRAFT, REVIEWED, PUBLISHED, SUPERSEDED, CANCELLED }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "roster_period_id", nullable = false)
    private Long rosterPeriodId;
    @Column(name = "version_number", nullable = false)
    private int versionNumber;
    @Column(name = "parent_version_id")
    private Long parentVersionId;
    @Enumerated(EnumType.STRING) @Column(name = "version_status", nullable = false, length = 20)
    private Status status;
    @Column(name = "change_reason", length = 1000)
    private String changeReason;
    @Column(name = "created_by_user_account_id", nullable = false)
    private Long createdByUserAccountId;
    @Column(name = "published_by_user_account_id")
    private Long publishedByUserAccountId;
    @Column(name = "published_at_utc")
    private Instant publishedAtUtc;
    @Column(name = "created_at_utc", nullable = false, updatable = false)
    private Instant createdAtUtc;
    @Column(name = "updated_at_utc", nullable = false)
    private Instant updatedAtUtc;
    @Version @Column(name = "row_version", nullable = false)
    private long rowVersion;

    protected RosterVersion() { }

    public RosterVersion(Long periodId, int number, Long parentId, String reason, Long actorId, Instant now) {
        rosterPeriodId = periodId;
        versionNumber = number;
        parentVersionId = parentId;
        changeReason = reason;
        createdByUserAccountId = actorId;
        status = Status.DRAFT;
        createdAtUtc = updatedAtUtc = now;
    }

    public void publish(Long actorId, Instant now) {
        status = Status.PUBLISHED;
        publishedByUserAccountId = actorId;
        publishedAtUtc = now;
        updatedAtUtc = now;
    }

    public void supersede(Instant now) {
        if (status != Status.PUBLISHED) throw new IllegalStateException("Only a published version can be superseded.");
        status = Status.SUPERSEDED;
        updatedAtUtc = now;
    }

    public void touch(Instant now) {
        if (status != Status.DRAFT && status != Status.REVIEWED) {
            throw new IllegalStateException("Only a draft roster version can be changed.");
        }
        updatedAtUtc = now;
    }
    public void cancel(Instant now) {
        if (status != Status.DRAFT && status != Status.REVIEWED) {
            throw new IllegalStateException("Only a draft or reviewed roster can be cancelled.");
        }
        status = Status.CANCELLED;
        updatedAtUtc = now;
    }

    public Long getId() { return id; }
    public Long getRosterPeriodId() { return rosterPeriodId; }
    public int getVersionNumber() { return versionNumber; }
    public Long getParentVersionId() { return parentVersionId; }
    public Status getStatus() { return status; }
    public String getChangeReason() { return changeReason; }
    public Long getCreatedByUserAccountId() { return createdByUserAccountId; }
    public Long getPublishedByUserAccountId() { return publishedByUserAccountId; }
    public Instant getPublishedAtUtc() { return publishedAtUtc; }
    public long getRowVersion() { return rowVersion; }
    public String getRosterCode() {
        return "ROSTER-" + String.format(java.util.Locale.ROOT, "%06d", id == null ? 0 : id);
    }
}
