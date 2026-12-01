package com.holidayroster.roster.infrastructure;

import com.holidayroster.roster.domain.Assignment;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.util.Optional;

public interface AssignmentRepository extends JpaRepository<Assignment, Long> {
    List<Assignment> findByRosterVersionIdOrderById(Long versionId);
    List<Assignment> findByRosterVersionIdAndRosterSlotId(Long rosterVersionId, Long rosterSlotId);
    boolean existsByRosterVersionIdAndHolidayIdAndEmployeeId(Long versionId, Long holidayId, Long employeeId);
    boolean existsByRosterSlotId(Long rosterSlotId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Assignment a where a.id = :id")
    Optional<Assignment> findByIdForUpdate(@Param("id") Long id);

    @Query(value = """
            select a.employee_id, count(distinct concat(a.holiday_id, ':', s.slot_type, ':', s.slot_number))
            from assignment a
            join roster_slot s on s.id = a.roster_slot_id
            join roster_version v on v.id = a.roster_version_id
            where v.version_status = 'PUBLISHED' and s.slot_type = 'PRIMARY'
            group by a.employee_id
            """, nativeQuery = true)
    List<Object[]> effectivePrimaryCredits();

    @Query(value = """
            select a.employee_id, max(coalesce(snapshot.holiday_date_snapshot, h.holiday_date))
            from assignment a
            join roster_slot s on s.id = a.roster_slot_id
            join roster_version v on v.id = a.roster_version_id
            join holiday h on h.id = a.holiday_id
            left join roster_holiday_requirement_snapshot snapshot
                on snapshot.roster_version_id = a.roster_version_id and snapshot.holiday_id = a.holiday_id
            where v.version_status = 'PUBLISHED' and s.slot_type = 'PRIMARY'
            group by a.employee_id
            """, nativeQuery = true)
    List<Object[]> lastEffectivePrimaryDates();

    @Query("select count(a) from Assignment a where a.rosterVersionId = :versionId and a.holidayId = :holidayId")
    long countByVersionAndHoliday(@Param("versionId") Long versionId, @Param("holidayId") Long holidayId);
}
