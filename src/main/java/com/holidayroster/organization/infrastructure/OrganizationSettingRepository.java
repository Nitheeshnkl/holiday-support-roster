package com.holidayroster.organization.infrastructure;

import com.holidayroster.organization.domain.OrganizationSetting;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.repository.Repository;

public interface OrganizationSettingRepository extends Repository<OrganizationSetting, Long> {
    <S extends OrganizationSetting> S save(S entity);
    Optional<OrganizationSetting> findById(Long id);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from OrganizationSetting s where s.id = :id")
    Optional<OrganizationSetting> findByIdForUpdate(@Param("id") Long id);
}
