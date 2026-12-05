package com.holidayroster.roster.infrastructure;

import com.holidayroster.roster.domain.AssignmentExplanation;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AssignmentExplanationRepository extends JpaRepository<AssignmentExplanation, Long> {
    Optional<AssignmentExplanation> findByAssignmentId(Long assignmentId);
}
