package vn.cty.chamcong.domain.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.cty.chamcong.domain.entities.Employee;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface EmployeeRepository
        extends JpaRepository<Employee, Long>, JpaSpecificationExecutor<Employee> {

    Optional<Employee> findByEmployeeCodeAndCompanyId(String employeeCode, Long companyId);

    boolean existsByEmployeeCodeAndCompanyId(String employeeCode, Long companyId);

    List<Employee> findByDepartmentIdAndActiveTrue(Long departmentId);

    /** Nhân viên cần tính công trong một ngày: còn làm việc và không được miễn chấm công. */
    @Query("""
            select e from Employee e
            where e.active = true
              and e.exemptFromTimekeeping = false
              and e.hireDate <= :date
              and (e.resignDate is null or e.resignDate >= :date)
            """)
    List<Employee> findActiveOn(@Param("date") LocalDate date);

    @Query("""
            select e.id from Employee e
            where e.active = true
              and e.exemptFromTimekeeping = false
              and e.hireDate <= :date
              and (e.resignDate is null or e.resignDate >= :date)
            """)
    List<Long> findActiveIdsOn(@Param("date") LocalDate date);
}
