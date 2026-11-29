package com.holidayroster.replacement.infrastructure;

import com.holidayroster.replacement.domain.StandbyActivation;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

public interface StandbyActivationRepository extends JpaRepository<StandbyActivation, Long> {
    Optional<StandbyActivation> findByPrimaryAssignmentId(Long primaryAssignmentId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from StandbyActivation s where s.primaryAssignmentId = :primaryAssignmentId")
    Optional<StandbyActivation> findByPrimaryAssignmentIdForUpdate(@Param("primaryAssignmentId") Long primaryAssignmentId);
}
