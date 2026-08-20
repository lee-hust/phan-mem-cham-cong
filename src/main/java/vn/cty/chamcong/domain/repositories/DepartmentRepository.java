package vn.cty.chamcong.domain.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import vn.cty.chamcong.domain.entities.Department;

import java.util.List;

public interface DepartmentRepository extends JpaRepository<Department, Long> {

    List<Department> findByCompanyIdAndActiveTrue(Long companyId);

    List<Department> findByParentId(Long parentId);

    List<Department> findByTreePathStartingWith(String prefix);
}
