package com.holidayroster.calendar.domain;

import jakarta.persistence.*;
import java.time.*;
import java.util.Objects;

@Entity
@Table(name = "holiday")
public class Holiday {
    public enum Status { ACTIVE, INACTIVE, CANCELLED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "holiday_name", nullable = false, length = 160)
    private String name;

    @Column(name = "description", length = 500)
    private String description;

    @Column(name = "category", length = 60)
    private String category;

    @Column(name = "holiday_date", nullable = false, unique = true)
    private LocalDate holidayDate;

    @Column(name = "primary_count", nullable = false, columnDefinition = "SMALLINT UNSIGNED")
    private short primaryCount;

    @Column(name = "standby_count", nullable = false, columnDefinition = "SMALLINT UNSIGNED")
    private short standbyCount;

    @Column(name = "duty_window_start_utc")
    private LocalDateTime dutyWindowStart;

    @Column(name = "duty_window_end_utc")
    private LocalDateTime dutyWindowEnd;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status;

    @Column(name = "created_at_utc", nullable = false, updatable = false)
    private Instant createdAtUtc;

    @Column(name = "updated_at_utc", nullable = false)
    private Instant updatedAtUtc;

    @Version
    @Column(name = "row_version", nullable = false)
    private long rowVersion;

    protected Holiday() {}

    public Holiday(String n, LocalDate d, int p, int s, LocalDateTime start, LocalDateTime end, Instant now) {
        this(n, null, null, d, p, s, start, end, Status.ACTIVE, now);
    }

    public Holiday(String n, String description, String category, LocalDate d, int p, int s,
            LocalDateTime start, LocalDateTime end, Status status, Instant now) {
        apply(n, description, category, d, p, s, start, end, status);
        createdAtUtc = updatedAtUtc = Objects.requireNonNull(now);
    }

    public void update(String n, LocalDate d, int p, int s, LocalDateTime start, LocalDateTime end, Instant now) {
        update(n, this.description, this.category, d, p, s, start, end, this.status, now);
    }

    public void update(String n, String description, String category, LocalDate d, int p, int s,
            LocalDateTime start, LocalDateTime end, Status status, Instant now) {
        apply(n, description, category, d, p, s, start, end, status == null ? this.status : status);
        updatedAtUtc = Objects.requireNonNull(now);
    }

    private void apply(String n, String description, String category, LocalDate d, int p, int s,
            LocalDateTime start, LocalDateTime end, Status status) {
        if (n == null || n.isBlank() || n.trim().length() > 160) {
            throw new IllegalArgumentException("name is required and must be at most 160 characters.");
        }
        if (description != null && description.trim().length() > 500) {
            throw new IllegalArgumentException("description must be at most 500 characters.");
        }
        if (category != null && category.trim().length() > 60) {
            throw new IllegalArgumentException("category must be at most 60 characters.");
        }
        if (d == null || p < 1 || s < 0 || p > Short.MAX_VALUE || s > Short.MAX_VALUE) {
            throw new IllegalArgumentException("holiday date and explicit valid staffing counts are required.");
        }
        if (start != null && end != null && end.isBefore(start)) {
            throw new IllegalArgumentException("dutyWindowEnd must not precede dutyWindowStart.");
        }
        this.name = n.trim();
        this.description = (description == null || description.isBlank()) ? null : description.trim();
        this.category = (category == null || category.isBlank()) ? null : category.trim();
        this.holidayDate = d;
        this.primaryCount = (short) p;
        this.standbyCount = (short) s;
        this.dutyWindowStart = start;
        this.dutyWindowEnd = end;
        this.status = status == null ? Status.ACTIVE : status;
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public String getCategory() { return category; }
    public LocalDate getHolidayDate() { return holidayDate; }
    public int getPrimaryCount() { return primaryCount; }
    public int getStandbyCount() { return standbyCount; }
    public LocalDateTime getDutyWindowStart() { return dutyWindowStart; }
    public LocalDateTime getDutyWindowEnd() { return dutyWindowEnd; }
    public Status getStatus() { return status; }
    public long getRowVersion() { return rowVersion; }
}
