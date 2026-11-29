package com.holidayroster.organization.infrastructure;

import com.holidayroster.organization.domain.UserAccount;
import java.util.Optional;
import org.springframework.data.repository.Repository;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Account persistence operations used by organization, authentication and lifecycle workflows. */
public interface UserAccountRepository extends Repository<UserAccount, Long> {
    long count();
    <S extends UserAccount> S save(S entity);
    Optional<UserAccount> findById(Long id);
    Optional<UserAccount> findByUsernameIgnoreCase(String username);
    Optional<UserAccount> findByEmailIgnoreCase(String email);
    Optional<UserAccount> findByEmployeeId(Long employeeId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from UserAccount a where lower(a.username) = lower(:identity) "
            + "or lower(a.email) = lower(:identity)")
    Optional<UserAccount> findByIdentityForUpdate(@Param("identity") String identity);
}
