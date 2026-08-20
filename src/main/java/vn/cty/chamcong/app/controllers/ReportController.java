package vn.cty.chamcong.app.controllers;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import vn.cty.chamcong.app.dtos.filter.ReportParam;
import vn.cty.chamcong.app.response.ReportAttendanceResponse;
import vn.cty.chamcong.app.response.ReportPayrollResponse;
import vn.cty.chamcong.app.response.ResponsePage;
import vn.cty.chamcong.config.AppProperties;
import vn.cty.chamcong.domain.entities.ReportAttendance;
import vn.cty.chamcong.domain.entities.ReportPayroll;
import vn.cty.chamcong.domain.enums.ReportPeriodType;
import vn.cty.chamcong.domain.enums.ReportScopeType;
import vn.cty.chamcong.domain.exceptions.ErrorMessageOm;
import vn.cty.chamcong.domain.exceptions.ExceptionOm;
import vn.cty.chamcong.domain.repositories.ReportAttendanceRepository;
import vn.cty.chamcong.domain.repositories.ReportPayrollRepository;
import vn.cty.chamcong.domain.repositories.ReportSpecifications;

/**
 * Tra cứu báo cáo thống kê đã tổng hợp sẵn.
 *
 * <p>Chỉ đọc — mọi số liệu ở đây do job dựng sẵn, endpoint không tính toán gì. Nhờ vậy màn hình
 * báo cáo mở tức thì kể cả khi bảng công có hàng triệu dòng.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/report")
@Tag(name = "Báo cáo", description = "Thống kê chuyên cần và lương theo nhân viên, phòng ban, công ty")
public class ReportController {

  private final ReportAttendanceRepository reportAttendanceRepository;
  private final ReportPayrollRepository reportPayrollRepository;
  private final AppProperties properties;

  @GetMapping("/attendance")
  @PreAuthorize("hasAuthority('timesheet:view')")
  @Operation(summary = "Thống kê chuyên cần, lọc theo cấp và chu kỳ")
  public ResponsePage<ReportAttendance, ReportAttendanceResponse> getAttendanceReport(
      @ModelAttribute ReportParam reportParam,
      @PageableDefault(size = 50, sort = "scopeName") Pageable pageable) {

    Page<ReportAttendance> page =
        reportAttendanceRepository.findAll(
            ReportSpecifications.report(
                properties.getDefaultCompanyId(),
                reportParam.getScopeType(),
                reportParam.getPeriodType(),
                reportParam.getPeriodKey(),
                reportParam.getDepartmentId(),
                reportParam.getKeyword()),
            pageable);
    return new ResponsePage<>(page, ReportAttendanceResponse::from);
  }

  @GetMapping("/payroll")
  @PreAuthorize("hasAuthority('payroll:view')")
  @Operation(summary = "Thống kê lương, lọc theo cấp và chu kỳ")
  public ResponsePage<ReportPayroll, ReportPayrollResponse> getPayrollReport(
      @ModelAttribute ReportParam reportParam,
      @PageableDefault(size = 50, sort = "scopeName") Pageable pageable) {

    Page<ReportPayroll> page =
        reportPayrollRepository.findAll(
            ReportSpecifications.report(
                properties.getDefaultCompanyId(),
                reportParam.getScopeType(),
                reportParam.getPeriodType(),
                reportParam.getPeriodKey(),
                reportParam.getDepartmentId(),
                reportParam.getKeyword()),
            pageable);
    return new ResponsePage<>(page, ReportPayrollResponse::from);
  }

  @GetMapping("/attendance/company/{periodKey}")
  @PreAuthorize("hasAuthority('timesheet:view')")
  @Operation(summary = "Một dòng tổng hợp toàn công ty của một chu kỳ")
  public ReportAttendanceResponse getCompanyAttendance(@PathVariable String periodKey) {
    return reportAttendanceRepository
        .findByCompanyIdAndScopeTypeAndScopeIdAndPeriodTypeAndPeriodKey(
            properties.getDefaultCompanyId(),
            ReportScopeType.COMPANY,
            0L,
            periodTypeOf(periodKey),
            periodKey)
        .map(ReportAttendanceResponse::from)
        .orElseThrow(
            () ->
                new ExceptionOm(
                    ErrorMessageOm.NOT_FOUND,
                    "Chưa có báo cáo chuyên cần cho chu kỳ " + periodKey));
  }

  @GetMapping("/payroll/company/{periodKey}")
  @PreAuthorize("hasAuthority('payroll:view')")
  @Operation(summary = "Một dòng tổng hợp quỹ lương toàn công ty của một chu kỳ")
  public ReportPayrollResponse getCompanyPayroll(@PathVariable String periodKey) {
    return reportPayrollRepository
        .findByCompanyIdAndScopeTypeAndScopeIdAndPeriodTypeAndPeriodKey(
            properties.getDefaultCompanyId(),
            ReportScopeType.COMPANY,
            0L,
            periodTypeOf(periodKey),
            periodKey)
        .map(ReportPayrollResponse::from)
        .orElseThrow(
            () ->
                new ExceptionOm(
                    ErrorMessageOm.NOT_FOUND, "Chưa có báo cáo lương cho chu kỳ " + periodKey));
  }

  @GetMapping("/attendance/department/{periodKey}")
  @PreAuthorize("hasAuthority('timesheet:view')")
  @Operation(summary = "Bảng so sánh toàn bộ phòng ban trong một chu kỳ")
  public List<ReportAttendanceResponse> getDepartmentAttendance(@PathVariable String periodKey) {
    return reportAttendanceRepository
        .findByCompanyIdAndPeriodTypeAndPeriodKeyAndScopeType(
            properties.getDefaultCompanyId(),
            periodTypeOf(periodKey),
            periodKey,
            ReportScopeType.DEPARTMENT)
        .stream()
        .map(ReportAttendanceResponse::from)
        .toList();
  }

  @GetMapping("/attendance/late-ranking/{periodKey}")
  @PreAuthorize("hasAuthority('timesheet:view')")
  @Operation(summary = "Xếp hạng nhân viên đi muộn nhiều nhất trong một chu kỳ")
  public ResponsePage<ReportAttendance, ReportAttendanceResponse> getLateRanking(
      @PathVariable String periodKey,
      @PageableDefault(size = 20, sort = "lateCount", direction = Sort.Direction.DESC)
          Pageable pageable) {

    Page<ReportAttendance> page =
        reportAttendanceRepository.findAll(
            ReportSpecifications.report(
                properties.getDefaultCompanyId(),
                ReportScopeType.EMPLOYEE,
                periodTypeOf(periodKey),
                periodKey,
                null,
                null),
            pageable);
    return new ResponsePage<>(page, ReportAttendanceResponse::from);
  }

  /** {@code 2026-08} là chu kỳ tháng, {@code 2026} là chu kỳ năm. */
  private ReportPeriodType periodTypeOf(String periodKey) {
    if (periodKey == null || periodKey.isBlank()) {
      throw new ExceptionOm(ErrorMessageOm.VALIDATION_FAILED, "Chu kỳ không được để trống");
    }
    if (periodKey.length() == 4) {
      return ReportPeriodType.YEAR;
    }
    if (periodKey.length() == 7 && periodKey.charAt(4) == '-') {
      return ReportPeriodType.MONTH;
    }
    throw new ExceptionOm(
        ErrorMessageOm.VALIDATION_FAILED,
        "Chu kỳ phải có dạng 2026 (năm) hoặc 2026-08 (tháng), nhận được: " + periodKey);
  }
}
