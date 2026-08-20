package vn.cty.chamcong.app.controllers;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import vn.cty.chamcong.app.dtos.EmployeeDto;
import vn.cty.chamcong.app.dtos.filter.EmployeeParam;
import vn.cty.chamcong.app.response.EmployeeResponse;
import vn.cty.chamcong.app.response.ResponsePage;
import vn.cty.chamcong.domain.entities.Employee;
import vn.cty.chamcong.domain.services.EmployeeService;

/** Hồ sơ nhân viên. */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/employee")
@Tag(name = "Nhân sự", description = "Quản lý hồ sơ nhân viên")
public class EmployeeController {

  private final EmployeeService employeeService;

  @GetMapping
  @Operation(summary = "Tìm kiếm nhân viên, tự động giới hạn theo phạm vi dữ liệu của bạn")
  public ResponsePage<Employee, EmployeeResponse> getAllEmployees(
      @ModelAttribute EmployeeParam employeeParam,
      @PageableDefault(size = 20, sort = "employeeCode") Pageable pageable) {
    return employeeService.getAllEmployees(employeeParam, pageable);
  }

  @GetMapping("/{id}")
  @Operation(summary = "Chi tiết một nhân viên")
  public EmployeeResponse getEmployeeById(@PathVariable Long id) {
    return employeeService.getEmployeeById(id);
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(summary = "Tạo hồ sơ nhân viên mới")
  public EmployeeResponse createEmployee(@RequestBody @Valid EmployeeDto employeeDto) {
    return employeeService.createEmployee(employeeDto);
  }
}
