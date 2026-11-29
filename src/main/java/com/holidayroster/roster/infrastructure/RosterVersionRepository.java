package com.holidayroster.roster.infrastructure;

import com.holidayroster.roster.domain.RosterVersion;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RosterVersionRepository extends JpaRepository<RosterVersion, Long> {
    List<RosterVersion> findByRosterPeriodIdOrderByVersionNumberDesc(Long rosterPeriodId);
    List<RosterVersion> findByRosterPeriodIdAndStatusOrderByVersionNumberDesc(Long rosterPeriodId, RosterVersion.Status status);
    int countByRosterPeriodId(Long rosterPeriodId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from RosterVersion v where v.id = :id")
    Optional<RosterVersion> findByIdForUpdate(@Param("id") Long id);

    @Query(value = """
            select holiday_date_snapshot
            from roster_holiday_requirement_snapshot
            where roster_version_id = :versionId and holiday_id = :holidayId
            """, nativeQuery = true)
    Optional<LocalDate> findHolidayDateSnapshot(@Param("versionId") Long versionId,
                                                @Param("holidayId") Long holidayId);
}
