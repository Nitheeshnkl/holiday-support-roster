package com.holidayroster.availability.infrastructure;

import com.holidayroster.availability.domain.AvailabilityOnBehalfGrant;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface AvailabilityOnBehalfGrantRepository extends Repository<AvailabilityOnBehalfGrant, Long> {
    <S extends AvailabilityOnBehalfGrant> S save(S grant);
    Optional<AvailabilityOnBehalfGrant> findById(Long id);
    List<AvailabilityOnBehalfGrant> findAllByOrderByIdDesc();
    List<AvailabilityOnBehalfGrant> findByGranteeUserAccountIdAndEmployeeIdOrderByValidFromDesc(
            Long granteeUserAccountId, Long employeeId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select g from AvailabilityOnBehalfGrant g where g.id = :id")
    Optional<AvailabilityOnBehalfGrant> findByIdForUpdate(@Param("id") Long id);

    @Query("""
            select count(g) from AvailabilityOnBehalfGrant g
            where g.granteeUserAccountId = :accountId and g.employeeId = :employeeId
              and g.revokedAtUtc is null and g.validFrom <= :fromDate and g.validTo >= :toDate
            """)
    long countCoverage(@Param("accountId") Long accountId, @Param("employeeId") Long employeeId,
            @Param("fromDate") LocalDate fromDate, @Param("toDate") LocalDate toDate);

    @Query("""
            select count(g) from AvailabilityOnBehalfGrant g
            where g.granteeUserAccountId = :accountId and g.employeeId = :employeeId
              and g.revokedAtUtc is null and g.validFrom <= :toDate and g.validTo >= :fromDate
            """)
    long countOverlapping(@Param("accountId") Long accountId, @Param("employeeId") Long employeeId,
            @Param("fromDate") LocalDate fromDate, @Param("toDate") LocalDate toDate);
}
