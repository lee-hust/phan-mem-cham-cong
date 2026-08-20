package vn.cty.chamcong.app.dtos;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Dữ liệu tạo mới hoặc cập nhật hồ sơ nhân viên. */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class EmployeeDto {

  @NotBlank(message = "Mã nhân viên không được để trống")
  @Size(max = 30, message = "Mã nhân viên tối đa 30 ký tự")
  private String employeeCode;

  @NotBlank(message = "Họ tên không được để trống")
  @Size(max = 255, message = "Họ tên tối đa 255 ký tự")
  private String fullName;

  @Pattern(regexp = "MALE|FEMALE|OTHER", message = "Giới tính phải là MALE, FEMALE hoặc OTHER")
  private String gender;

  private LocalDate dateOfBirth;

  @Pattern(regexp = "^$|^[0-9+\\-. ]{8,20}$", message = "Số điện thoại không hợp lệ")
  private String phone;

  @Email(message = "Email công việc không hợp lệ")
  private String workEmail;

  private Long branchId;
  private Long departmentId;
  private Long positionId;
  private Long directManagerId;

  @NotNull(message = "Ngày vào làm không được để trống")
  private LocalDate hireDate;

  private LocalDate probationEndDate;
  private Long defaultScheduleId;
  private boolean allowMobileCheckin;
  private boolean exemptFromTimekeeping;
}
