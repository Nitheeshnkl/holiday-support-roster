package com.holidayroster.handover.infrastructure;

import com.holidayroster.handover.domain.HandoverReport;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface HandoverReportRepository extends JpaRepository<HandoverReport, Long> {
    Page<HandoverReport> findByAssignmentIdOrderByCreatedAtUtcDesc(Long assignmentId, Pageable pageable);
    Page<HandoverReport> findByAuthorUserAccountIdOrderByCreatedAtUtcDesc(Long accountId, Pageable pageable);
    List<HandoverReport> findByAssignmentIdOrderByCreatedAtUtcDesc(Long assignmentId);

    @Query(value = """
            select r.* from handover_report r
            join assignment a on a.id = r.assignment_id
            join roster_slot s on s.id = a.roster_slot_id
            join holiday h on h.id = a.holiday_id
            left join roster_holiday_requirement_snapshot rhs
              on rhs.roster_version_id = a.roster_version_id and rhs.holiday_id = a.holiday_id
            where (:assignmentId is null or r.assignment_id = :assignmentId)
              and (r.author_user_account_id = :accountId or a.employee_id = :ownEmployeeId
                   or exists (
                       select 1 from team_membership tm where tm.employee_id = a.employee_id
                         and tm.membership_status = 'ACTIVE'
                         and tm.valid_from <= coalesce(rhs.holiday_date_snapshot, h.holiday_date)
                         and (tm.valid_to is null or tm.valid_to >= coalesce(rhs.holiday_date_snapshot, h.holiday_date))
                         and tm.team_id in (:teamIds)
                   ))
            order by r.created_at_utc desc, r.id desc
            """,
            countQuery = """
                    select count(*) from handover_report r
                    join assignment a on a.id = r.assignment_id
                    join holiday h on h.id = a.holiday_id
                    left join roster_holiday_requirement_snapshot rhs
                      on rhs.roster_version_id = a.roster_version_id and rhs.holiday_id = a.holiday_id
                    where (:assignmentId is null or r.assignment_id = :assignmentId)
                      and (r.author_user_account_id = :accountId or a.employee_id = :ownEmployeeId
                           or exists (
                               select 1 from team_membership tm where tm.employee_id = a.employee_id
                                 and tm.membership_status = 'ACTIVE'
                                 and tm.valid_from <= coalesce(rhs.holiday_date_snapshot, h.holiday_date)
                                 and (tm.valid_to is null or tm.valid_to >= coalesce(rhs.holiday_date_snapshot, h.holiday_date))
                                 and tm.team_id in (:teamIds)
                           ))
                    """, nativeQuery = true)
    Page<HandoverReport> findVisible(@Param("accountId") Long accountId,
                                     @Param("ownEmployeeId") Long ownEmployeeId,
                                     @Param("assignmentId") Long assignmentId,
                                     @Param("teamIds") Collection<Long> teamIds,
                                     Pageable pageable);

    Optional<HandoverReport> findByIdAndAssignmentId(Long id, Long assignmentId);
}
