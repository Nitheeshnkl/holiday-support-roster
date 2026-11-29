package com.holidayroster.account.infrastructure;

import java.util.List;
import java.time.LocalDate;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

/** Reads only effective assignments; authority is never inferred from a client request. */
public interface AccountAuthorityRepository extends Repository<com.holidayroster.organization.domain.UserAccount, Long> {
    @Query(value = """
            select distinct r.role_code from user_role_assignment ura
            join app_role r on r.id = ura.role_id
            where ura.user_account_id = :accountId and ura.valid_from <= :businessDate
              and (ura.valid_to is null or ura.valid_to >= :businessDate)
            """, nativeQuery = true)
    List<String> effectiveRoleCodes(@Param("accountId") long accountId,
            @Param("businessDate") LocalDate businessDate);

    @Query(value = """
            select distinct p.permission_code from user_role_assignment ura
            join role_permission rp on rp.role_id = ura.role_id
            join permission p on p.id = rp.permission_id
            where ura.user_account_id = :accountId and ura.valid_from <= :businessDate
              and (ura.valid_to is null or ura.valid_to >= :businessDate)
            """, nativeQuery = true)
    List<String> effectivePermissionCodes(@Param("accountId") long accountId,
            @Param("businessDate") LocalDate businessDate);

    @Query(value = """
            select distinct tla.team_id from team_lead_assignment tla
            where tla.employee_id = :employeeId and tla.valid_from <= :businessDate
              and (tla.valid_to is null or tla.valid_to >= :businessDate)
            """, nativeQuery = true)
    List<Long> effectiveTeamLeadTeamIds(@Param("employeeId") long employeeId,
            @Param("businessDate") LocalDate businessDate);

    @Query(value = """
            select distinct concat(g.scope_type, ':', coalesce(g.team_id, ''))
            from approval_authority_grant g
            where g.user_account_id = :accountId
              and g.authority_code = 'REPLACEMENT.APPROVE'
              and g.revoked_at_utc is null
              and g.valid_from <= :businessDate
              and g.valid_to >= :businessDate
            """, nativeQuery = true)
    List<String> effectiveReplacementApprovalScopes(@Param("accountId") long accountId,
            @Param("businessDate") LocalDate businessDate);
}
