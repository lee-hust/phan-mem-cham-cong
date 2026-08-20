package vn.cty.chamcong.app.dtos.filter;

import lombok.Getter;
import lombok.Setter;

/** Tham số lọc danh sách nhân viên. */
@Getter
@Setter
public class EmployeeParam {

  private String keyword;
  private Long departmentId;
  private Long branchId;
  private Boolean active;
  private String sortField;
  private String sortOrder;
}
