package com.holidayroster.roster.infrastructure;

import com.holidayroster.roster.domain.RosterPeriod;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.time.LocalDate;

public interface RosterPeriodRepository extends JpaRepository<RosterPeriod, Long> {
    boolean existsByPeriodCodeIgnoreCase(String periodCode);

    @Query("""
            select count(p) > 0 from RosterPeriod p
            where p.startDate <= :endDate and p.endDate >= :startDate
            """)
    boolean existsOverlappingPeriod(@Param("startDate") LocalDate startDate,
                                    @Param("endDate") LocalDate endDate);

    @Query("""
            select p from RosterPeriod p
            where p.startDate <= :endDate and p.endDate >= :startDate
            order by p.startDate asc, p.id asc
            """)
    java.util.List<RosterPeriod> findOverlappingPeriods(@Param("startDate") LocalDate startDate,
                                                        @Param("endDate") LocalDate endDate);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from RosterPeriod p where p.id = :id")
    Optional<RosterPeriod> findByIdForUpdate(@Param("id") Long id);
}
