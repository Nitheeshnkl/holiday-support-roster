package com.holidayroster.authorization.infrastructure;

import com.holidayroster.authorization.domain.ApprovalAuthorityGrant;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ApprovalAuthorityGrantRepository extends JpaRepository<ApprovalAuthorityGrant, Long> {
    List<ApprovalAuthorityGrant> findAllByAuthorityCodeAndRevokedAtUtcIsNull(String authorityCode);

    Page<ApprovalAuthorityGrant> findAllByOrderByIdDesc(Pageable pageable);

    Page<ApprovalAuthorityGrant> findByScopeTypeAndTeamIdInOrderByIdDesc(
            String scopeType, List<Long> teamIds, Pageable pageable);

    List<ApprovalAuthorityGrant> findByUserAccountIdAndAuthorityCodeAndRevokedAtUtcIsNullAndValidFromLessThanEqualAndValidToGreaterThanEqual(
            Long userAccountId, String authorityCode, LocalDate today, LocalDate validThrough);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select g from ApprovalAuthorityGrant g where g.id = :id")
    Optional<ApprovalAuthorityGrant> findByIdForUpdate(@Param("id") Long id);
}
