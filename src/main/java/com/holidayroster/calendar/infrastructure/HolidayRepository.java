package com.holidayroster.calendar.infrastructure;

import com.holidayroster.calendar.domain.Holiday;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface HolidayRepository extends JpaRepository<Holiday, Long> {
    Page<Holiday> findByHolidayDateBetweenOrderByHolidayDate(LocalDate from, LocalDate to, Pageable pageable);
    List<Holiday> findByStatusAndHolidayDateBetweenOrderByHolidayDateAsc(Holiday.Status status, LocalDate from, LocalDate to);
    List<Holiday> findByIdInAndStatusOrderByHolidayDateAsc(List<Long> ids, Holiday.Status status);
    Optional<Holiday> findByHolidayDate(LocalDate holidayDate);
    List<Holiday> findByHolidayDateIn(Collection<LocalDate> holidayDates);
    boolean existsByHolidayDateAndIdNot(LocalDate date, Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select h from Holiday h where h.id=:id")
    Optional<Holiday> findByIdForUpdate(Long id);

    @Query(value = """
            select exists(
                select 1
                from roster_holiday_requirement_snapshot rhs
                join roster_version rv on rv.id = rhs.roster_version_id
                where rhs.holiday_id = :holidayId and rv.version_status = 'PUBLISHED'
            )
            """, nativeQuery = true)
    boolean hasCurrentPublishedRosterReference(@Param("holidayId") Long holidayId);
}
