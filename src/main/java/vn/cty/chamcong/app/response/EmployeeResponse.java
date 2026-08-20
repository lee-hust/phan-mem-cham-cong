package vn.cty.chamcong.app.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import vn.cty.chamcong.domain.entities.Employee;

/** Bản tóm tắt nhân viên cho màn hình danh sách. */
@Data
@AllArgsConstructor
@NoArgsConstructor
@EqualsAndHashCode(callSuper = false)
@JsonInclude(JsonInclude.Include.NON_NULL)
public class EmployeeResponse {

  private Long id;
  private String employeeCode;
  private String fullName;
  private String phone;
  private String workEmail;
  private Long departmentId;
  private Long branchId;
  private Long positionId;
  private String employmentStatus;
  private String employeeType;
  private LocalDate hireDate;
  private boolean active;

  public static EmployeeResponse from(Employee e) {
    return new EmployeeResponse(
        e.getId(),
        e.getEmployeeCode(),
        e.getFullName(),
        e.getPhone(),
        e.getWorkEmail(),
        e.getDepartmentId(),
        e.getBranchId(),
        e.getPositionId(),
        e.getEmploymentStatus().name(),
        e.getEmployeeType().name(),
        e.getHireDate(),
        e.isActive());
  }
}
