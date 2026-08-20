package vn.cty.chamcong.domain.enums;

/** Cấp tổng hợp của một dòng báo cáo. */
public enum ReportScopeType {

  /** Một nhân viên. {@code scope_id} là {@code employee_id}. */
  EMPLOYEE,

  /** Một phòng ban, gộp mọi nhân viên thuộc phòng ban đó. {@code scope_id} là {@code department_id}. */
  DEPARTMENT,

  /** Toàn công ty. {@code scope_id} luôn bằng 0. */
  COMPANY
}
