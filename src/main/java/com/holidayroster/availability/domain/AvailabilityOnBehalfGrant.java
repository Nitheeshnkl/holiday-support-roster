package com.holidayroster.availability.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;

@Entity
@Table(name = "availability_on_behalf_grant")
public class AvailabilityOnBehalfGrant {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "grantee_user_account_id", nullable = false)
    private Long granteeUserAccountId;
    @Column(name = "employee_id", nullable = false)
    private Long employeeId;
    @Column(name = "valid_from", nullable = false)
    private LocalDate validFrom;
    @Column(name = "valid_to", nullable = false)
    private LocalDate validTo;
    @Column(name = "granted_by_user_account_id", nullable = false)
    private Long grantedByUserAccountId;
    @Column(name = "created_at_utc", nullable = false, updatable = false)
    private Instant createdAtUtc;
    @Column(name = "revoked_at_utc")
    private Instant revokedAtUtc;
    @Version @Column(name = "row_version", nullable = false)
    private long rowVersion;

    protected AvailabilityOnBehalfGrant() { }

    public AvailabilityOnBehalfGrant(Long granteeUserAccountId, Long employeeId,
            LocalDate validFrom, LocalDate validTo, Long grantedByUserAccountId, Instant now) {
        this.granteeUserAccountId = Objects.requireNonNull(granteeUserAccountId);
        this.employeeId = Objects.requireNonNull(employeeId);
        this.grantedByUserAccountId = Objects.requireNonNull(grantedByUserAccountId);
        if (validFrom == null || validTo == null || validTo.isBefore(validFrom)) {
            throw new IllegalArgumentException("A valid inclusive grant date interval is required.");
        }
        this.validFrom = validFrom;
        this.validTo = validTo;
        this.createdAtUtc = Objects.requireNonNull(now);
    }

    public void revoke(Instant now) {
        if (revokedAtUtc != null) throw new IllegalArgumentException("Grant has already been revoked.");
        revokedAtUtc = Objects.requireNonNull(now);
    }

    public Long getId() { return id; }
    public Long getGranteeUserAccountId() { return granteeUserAccountId; }
    public Long getEmployeeId() { return employeeId; }
    public LocalDate getValidFrom() { return validFrom; }
    public LocalDate getValidTo() { return validTo; }
    public Long getGrantedByUserAccountId() { return grantedByUserAccountId; }
    public Instant getCreatedAtUtc() { return createdAtUtc; }
    public Instant getRevokedAtUtc() { return revokedAtUtc; }
    public long getRowVersion() { return rowVersion; }
}
