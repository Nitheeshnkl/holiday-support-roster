package com.holidayroster.authorization.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "approval_authority_grant")
public class ApprovalAuthorityGrant {
    public enum ScopeType { ORGANISATION, TEAM }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "user_account_id", nullable = false)
    private Long userAccountId;
    @Column(name = "authority_code", nullable = false, length = 60)
    private String authorityCode;
    @Column(name = "scope_type", nullable = false, length = 20)
    private String scopeType;
    @Column(name = "team_id")
    private Long teamId;
    @Column(name = "valid_from", nullable = false)
    private LocalDate validFrom;
    @Column(name = "valid_to", nullable = false)
    private LocalDate validTo;
    @Column(name = "granted_by_user_account_id", nullable = false)
    private Long grantedByUserAccountId;
    @Column(nullable = false, length = 1000)
    private String reason;
    @Column(name = "created_at_utc", nullable = false, updatable = false)
    private Instant createdAtUtc;
    @Column(name = "revoked_at_utc")
    private Instant revokedAtUtc;
    @Column(name = "revoked_by_user_account_id")
    private Long revokedByUserAccountId;
    @Version @Column(name = "row_version", nullable = false)
    private long rowVersion;

    protected ApprovalAuthorityGrant() { }

    public ApprovalAuthorityGrant(Long userAccountId, ScopeType scopeType, Long teamId,
                                  LocalDate validFrom, LocalDate validTo, Long grantorId,
                                  String reason, Instant createdAtUtc) {
        this.userAccountId = userAccountId;
        this.authorityCode = "REPLACEMENT.APPROVE";
        this.scopeType = scopeType.name();
        this.teamId = teamId;
        this.validFrom = validFrom;
        this.validTo = validTo;
        this.grantedByUserAccountId = grantorId;
        this.reason = reason;
        this.createdAtUtc = createdAtUtc;
    }

    public void revoke(Long revokerId, Instant now) {
        if (revokedAtUtc != null) throw new IllegalStateException("Grant has already been revoked.");
        revokedAtUtc = now;
        revokedByUserAccountId = revokerId;
    }

    public Long getId() { return id; }
    public Long getUserAccountId() { return userAccountId; }
    public String getAuthorityCode() { return authorityCode; }
    public String getScopeType() { return scopeType; }
    public Long getTeamId() { return teamId; }
    public LocalDate getValidFrom() { return validFrom; }
    public LocalDate getValidTo() { return validTo; }
    public Long getGrantedByUserAccountId() { return grantedByUserAccountId; }
    public String getReason() { return reason; }
    public Instant getCreatedAtUtc() { return createdAtUtc; }
    public Instant getRevokedAtUtc() { return revokedAtUtc; }
    public Long getRevokedByUserAccountId() { return revokedByUserAccountId; }
    public long getRowVersion() { return rowVersion; }
}
