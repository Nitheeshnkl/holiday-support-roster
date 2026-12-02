package com.holidayroster.organization.infrastructure;

import com.holidayroster.organization.domain.Employee;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.repository.Repository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.util.Collection;
import java.util.List;

public interface EmployeeRepository extends Repository<Employee, Long> {
    <S extends Employee> S save(S entity);
    Optional<Employee> findById(Long id);
    Page<Employee> findAll(Pageable pageable);
    Page<Employee> findByIdIn(Collection<Long> ids, Pageable pageable);
    java.util.List<Employee> findByIdIn(Collection<Long> ids);
    Page<Employee> findByStatus(Employee.Status status, Pageable pageable);
    java.util.List<Employee> findByStatus(Employee.Status status);
    Page<Employee> findByIdInAndStatus(Collection<Long> ids, Employee.Status status, Pageable pageable);
    Optional<Employee> findByIdAndStatus(Long id, Employee.Status status);
    Optional<Employee> findByWorkEmailIgnoreCase(String workEmail);
    Optional<Employee> findByEmployeeCodeIgnoreCase(String employeeCode);
    boolean existsByEmployeeCodeIgnoreCase(String employeeCode);
    boolean existsByWorkEmailIgnoreCase(String workEmail);
    @Query("select upper(e.employeeCode) from Employee e where upper(e.employeeCode) in :codes")
    List<String> findExistingEmployeeCodes(@Param("codes") Collection<String> codes);
    @Query("select lower(e.workEmail) from Employee e where lower(e.workEmail) in :emails")
    List<String> findExistingEmployeeEmails(@Param("emails") Collection<String> emails);
    @Query("""
            select e from Employee e
            where (:active is null or (:active = true and e.status = com.holidayroster.organization.domain.Employee.Status.ACTIVE)
                   or (:active = false and e.status = com.holidayroster.organization.domain.Employee.Status.INACTIVE))
              and (:search is null or :search = '' or lower(e.employeeCode) like lower(concat('%', :search, '%'))
                   or lower(e.firstName) like lower(concat('%', :search, '%'))
                   or lower(e.lastName) like lower(concat('%', :search, '%'))
                   or lower(concat(e.firstName, ' ', e.lastName)) like lower(concat('%', :search, '%')))
            """)
    Page<Employee> search(@Param("active") Boolean active,
                          @Param("search") String search,
                          Pageable pageable);
    @Query("select count(e) from Employee e where e.status = com.holidayroster.organization.domain.Employee.Status.ACTIVE and e.rotationEligibleFrom is not null and e.rotationEligibleFrom <= :date and (e.rotationEligibleTo is null or e.rotationEligibleTo >= :date)")
    long countActiveRotationEligibleOn(@Param("date") java.time.LocalDate date);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from Employee e where e.id = :id")
    Optional<Employee> findByIdForUpdate(@Param("id") Long id);
}
