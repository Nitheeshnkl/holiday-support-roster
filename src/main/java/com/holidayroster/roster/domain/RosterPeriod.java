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
import java.time.LocalDate;

@Entity
@Table(name = "roster_period")
public class RosterPeriod {
    public enum Status { OPEN, IN_REVIEW, PUBLISHED, CLOSED }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "period_code", nullable = false, length = 40, unique = true)
    private String periodCode;
    @Column(name = "period_name", nullable = false, length = 120)
    private String periodName;
    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;
    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;
    @Enumerated(EnumType.STRING) @Column(name = "period_status", nullable = false, length = 20)
    private Status status;
    @Column(name = "created_at_utc", nullable = false, updatable = false)
    private Instant createdAtUtc;
    @Column(name = "updated_at_utc", nullable = false)
    private Instant updatedAtUtc;
    @Version @Column(name = "row_version", nullable = false)
    private long rowVersion;

    protected RosterPeriod() { }

    public RosterPeriod(String code, String name, LocalDate start, LocalDate end, Instant now) {
        if (code == null || code.isBlank() || code.trim().length() > 40
                || name == null || name.isBlank() || name.trim().length() > 120
                || start == null || end == null || end.isBefore(start)) {
            throw new IllegalArgumentException("A period code, name, and valid inclusive date range are required.");
        }
        periodCode = code.trim();
        periodName = name.trim();
        startDate = start;
        endDate = end;
        status = Status.OPEN;
        createdAtUtc = updatedAtUtc = now;
    }

    public void markPublished(Instant now) {
        status = Status.PUBLISHED;
        updatedAtUtc = now;
    }

    public Long getId() { return id; }
    public String getPeriodCode() { return periodCode; }
    public String getPeriodName() { return periodName; }
    public LocalDate getStartDate() { return startDate; }
    public LocalDate getEndDate() { return endDate; }
    public Status getStatus() { return status; }
    public long getRowVersion() { return rowVersion; }
}
