package com.holidayroster.replacement.infrastructure;

import com.holidayroster.replacement.domain.ReplacementDecision;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReplacementDecisionRepository extends JpaRepository<ReplacementDecision, Long> {
    List<ReplacementDecision> findByReplacementRequestIdOrderByDecidedAtUtcAsc(Long requestId);
    Optional<ReplacementDecision> findByIdempotencyKey(String idempotencyKey);
}
