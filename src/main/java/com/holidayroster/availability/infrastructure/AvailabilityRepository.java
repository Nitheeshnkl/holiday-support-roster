package com.holidayroster.availability.infrastructure;
import com.holidayroster.availability.domain.AvailabilityRecord; import jakarta.persistence.LockModeType; import java.time.LocalDate; import java.util.Optional; import org.springframework.data.domain.*; import org.springframework.data.jpa.repository.*; import org.springframework.data.repository.query.Param;
public interface AvailabilityRepository extends JpaRepository<AvailabilityRecord,Long>{
 Page<AvailabilityRecord> findByEmployeeIdAndStartDateLessThanEqualAndEndDateGreaterThanEqual(Long id,LocalDate to,LocalDate from,Pageable p);
 @Query("""
        select a from AvailabilityRecord a
        where a.employeeId = :employeeId and (:toDate is null or a.startDate <= :toDate)
          and (:fromDate is null or a.endDate >= :fromDate)
        """)
 Page<AvailabilityRecord> findForEmployee(@Param("employeeId") Long employeeId,
        @Param("toDate") LocalDate toDate, @Param("fromDate") LocalDate fromDate,
        Pageable pageable);
 @Query("""
        select a from AvailabilityRecord a
        where a.employeeId = :employeeId
          and (:toDate is null or a.startDate <= :toDate)
          and (:fromDate is null or a.endDate >= :fromDate)
          and exists (
              select m.id from TeamMembership m
              where m.employeeId = a.employeeId and m.teamId in :teamIds
                and m.status = com.holidayroster.organization.domain.TeamMembership.Status.ACTIVE
                and m.validFrom <= a.startDate and (m.validTo is null or m.validTo >= a.endDate)
          )
        """)
 Page<AvailabilityRecord> findVisibleWithinTeams(@Param("employeeId") Long employeeId,
        @Param("teamIds") java.util.Collection<Long> teamIds, @Param("toDate") LocalDate toDate,
        @Param("fromDate") LocalDate fromDate, Pageable pageable);
 @Query("select a from AvailabilityRecord a where a.status in (com.holidayroster.availability.domain.AvailabilityRecord.Status.ACTIVE, com.holidayroster.availability.domain.AvailabilityRecord.Status.APPROVED) and a.startDate <= :day and a.endDate >= :day")
 java.util.List<AvailabilityRecord> findEffectiveOn(@Param("day") LocalDate day);
 @Lock(LockModeType.PESSIMISTIC_WRITE) @Query("select a from AvailabilityRecord a where a.id=:id") Optional<AvailabilityRecord> findByIdForUpdate(Long id);
}
