package com.holidayroster.roster.infrastructure;

import com.holidayroster.roster.domain.GenerationRun;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GenerationRunRepository extends JpaRepository<GenerationRun, Long> {
    Optional<GenerationRun> findByIdempotencyKey(String idempotencyKey);
    List<GenerationRun> findByRosterVersionIdOrderByRunNumberDesc(Long versionId);
    Page<GenerationRun> findByRosterVersionIdIn(java.util.Collection<Long> versionIds, Pageable pageable);
    long countByRosterVersionId(Long versionId);
}
