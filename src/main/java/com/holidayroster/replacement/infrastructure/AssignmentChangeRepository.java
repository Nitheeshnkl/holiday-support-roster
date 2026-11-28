package com.holidayroster.replacement.infrastructure;

import com.holidayroster.replacement.domain.AssignmentChange;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AssignmentChangeRepository extends JpaRepository<AssignmentChange, Long> { }
