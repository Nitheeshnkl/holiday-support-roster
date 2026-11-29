package com.holidayroster.replacement.infrastructure;

import com.holidayroster.replacement.domain.StandbyVacancy;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StandbyVacancyRepository extends JpaRepository<StandbyVacancy, Long> {
    Optional<StandbyVacancy> findByReplacementRequestId(Long replacementRequestId);
    List<StandbyVacancy> findAllByOrderByCreatedAtUtcAscIdAsc();
    List<StandbyVacancy> findByStatusOrderByCreatedAtUtcAscIdAsc(StandbyVacancy.Status status);
    List<StandbyVacancy> findByRosterVersionIdOrderByCreatedAtUtcAscIdAsc(Long rosterVersionId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from StandbyVacancy v where v.id = :id")
    Optional<StandbyVacancy> findByIdForUpdate(@Param("id") Long id);
}
