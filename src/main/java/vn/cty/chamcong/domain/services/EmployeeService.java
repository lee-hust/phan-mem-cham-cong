package vn.cty.chamcong.domain.services;

import org.springframework.data.domain.Pageable;
import vn.cty.chamcong.app.dtos.EmployeeDto;
import vn.cty.chamcong.app.dtos.filter.EmployeeParam;
import vn.cty.chamcong.app.response.EmployeeResponse;
import vn.cty.chamcong.app.response.ResponsePage;
import vn.cty.chamcong.domain.entities.Employee;

/** Nghiệp vụ hồ sơ nhân viên. */
public interface EmployeeService {

  EmployeeResponse createEmployee(EmployeeDto employeeDto);

  EmployeeResponse getEmployeeById(Long id);

  ResponsePage<Employee, EmployeeResponse> getAllEmployees(
      EmployeeParam employeeParam, Pageable pageable);
}
