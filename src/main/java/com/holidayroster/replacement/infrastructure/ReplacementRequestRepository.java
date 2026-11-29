package com.holidayroster.replacement.infrastructure;

import com.holidayroster.replacement.domain.ReplacementRequest;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReplacementRequestRepository extends JpaRepository<ReplacementRequest, Long> {
    Optional<ReplacementRequest> findByIdempotencyKey(String idempotencyKey);
    Optional<ReplacementRequest> findByOriginalAssignmentIdAndSuggestedStandbyAssignmentIdAndRequestStatus(
            Long originalAssignmentId, Long standbyAssignmentId, String requestStatus);
    boolean existsByOriginalAssignmentIdAndRequestStatusIn(Long assignmentId, java.util.Collection<String> statuses);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from ReplacementRequest r where r.id = :id")
    Optional<ReplacementRequest> findByIdForUpdate(@Param("id") Long id);

    @Query(value = """
            select rr.* from replacement_request rr
            join assignment a on a.id = rr.original_assignment_id
            join roster_slot s on s.id = a.roster_slot_id
            join holiday h on h.id = s.holiday_id
            left join roster_holiday_requirement_snapshot rhs
              on rhs.roster_version_id = a.roster_version_id and rhs.holiday_id = a.holiday_id
            where (:status is null or rr.request_status = :status)
              and (
                rr.requested_for_employee_id = :ownEmployeeId
                or rr.requester_user_account_id = :accountId
                or exists (
                    select 1 from approval_authority_grant g
                    where g.user_account_id = :accountId
                      and g.authority_code = 'REPLACEMENT.APPROVE'
                      and g.revoked_at_utc is null
                      and g.valid_from <= coalesce(rhs.holiday_date_snapshot, h.holiday_date)
                      and g.valid_to >= coalesce(rhs.holiday_date_snapshot, h.holiday_date)
                      and (
                        g.scope_type = 'ORGANISATION'
                        or exists (
                            select 1 from team_membership tm
                            where tm.employee_id = rr.requested_for_employee_id
                              and tm.team_id = g.team_id
                              and tm.membership_status = 'ACTIVE'
                              and tm.valid_from <= coalesce(rhs.holiday_date_snapshot, h.holiday_date)
                              and (tm.valid_to is null or tm.valid_to >= coalesce(rhs.holiday_date_snapshot, h.holiday_date))
                        )
                      )
                )
              )
            order by rr.submitted_at_utc desc, rr.id desc
            """,
            countQuery = """
                    select count(*) from replacement_request rr
                    join assignment a on a.id = rr.original_assignment_id
                    join roster_slot s on s.id = a.roster_slot_id
                    join holiday h on h.id = s.holiday_id
                    left join roster_holiday_requirement_snapshot rhs
                      on rhs.roster_version_id = a.roster_version_id and rhs.holiday_id = a.holiday_id
                    where (:status is null or rr.request_status = :status)
                      and (
                        rr.requested_for_employee_id = :ownEmployeeId
                        or rr.requester_user_account_id = :accountId
                        or exists (
                            select 1 from approval_authority_grant g
                            where g.user_account_id = :accountId
                              and g.authority_code = 'REPLACEMENT.APPROVE'
                              and g.revoked_at_utc is null
                              and g.valid_from <= coalesce(rhs.holiday_date_snapshot, h.holiday_date)
                              and g.valid_to >= coalesce(rhs.holiday_date_snapshot, h.holiday_date)
                              and (
                                g.scope_type = 'ORGANISATION'
                                or exists (
                                    select 1 from team_membership tm
                                    where tm.employee_id = rr.requested_for_employee_id
                                      and tm.team_id = g.team_id
                                      and tm.membership_status = 'ACTIVE'
                                      and tm.valid_from <= coalesce(rhs.holiday_date_snapshot, h.holiday_date)
                                      and (tm.valid_to is null or tm.valid_to >= coalesce(rhs.holiday_date_snapshot, h.holiday_date))
                                )
                              )
                        )
                      )
                    """, nativeQuery = true)
    Page<ReplacementRequest> findVisible(@Param("status") String status,
                                         @Param("ownEmployeeId") Long ownEmployeeId,
                                         @Param("accountId") Long accountId, Pageable pageable);
}
