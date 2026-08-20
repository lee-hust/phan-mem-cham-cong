package vn.cty.chamcong.app.dtos.filter;

import lombok.Getter;
import lombok.Setter;
import vn.cty.chamcong.domain.enums.ReportPeriodType;
import vn.cty.chamcong.domain.enums.ReportScopeType;

/** Tham số lọc báo cáo thống kê. */
@Getter
@Setter
public class ReportParam {

  /** Tìm theo tên nhân viên hoặc tên phòng ban. */
  private String keyword;

  /** EMPLOYEE / DEPARTMENT / COMPANY. Bỏ trống để lấy cả ba cấp. */
  private ReportScopeType scopeType;

  /** MONTH / YEAR. Bỏ trống để lấy cả hai chu kỳ. */
  private ReportPeriodType periodType;

  /** {@code 2026-08} với chu kỳ tháng, {@code 2026} với chu kỳ năm. */
  private String periodKey;

  private Long departmentId;

  private String sortField;

  private String sortOrder;
}
