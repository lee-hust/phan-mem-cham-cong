package vn.cty.chamcong.app.controllers;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import vn.cty.chamcong.app.dtos.PeriodRunDto;
import vn.cty.chamcong.app.dtos.RecalculateDto;
import vn.cty.chamcong.app.dtos.filter.JobExecutionParam;
import vn.cty.chamcong.app.response.JobExecutionResponse;
import vn.cty.chamcong.app.response.ResponsePage;
import vn.cty.chamcong.config.security.SecurityUtils;
import vn.cty.chamcong.domain.entities.JobExecution;
import vn.cty.chamcong.domain.exceptions.ErrorMessageOm;
import vn.cty.chamcong.domain.exceptions.ExceptionOm;
import vn.cty.chamcong.domain.repositories.JobExecutionRepository;
import vn.cty.chamcong.domain.repositories.ReportSpecifications;
import vn.cty.chamcong.domain.services.BulkAttendanceCalculationService;
import vn.cty.chamcong.domain.services.PayrollCalculationService;
import vn.cty.chamcong.domain.services.ReportService;
import vn.cty.chamcong.domain.services.TimesheetPeriodService;

/**
 * Chạy tay các job theo lịch và tra cứu nhật ký chạy.
 *
 * <p>Mọi endpoint ở đây gọi đúng service mà scheduler gọi, nên chạy tay và chạy tự động không
 * bao giờ cho kết quả khác nhau. Cần thiết khi job đêm lỗi và phải chạy bù ngay trong giờ làm.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/job")
@Tag(name = "Job", description = "Chạy tay job theo lịch và tra cứu nhật ký")
public class JobController {

  private final JobExecutionRepository jobExecutionRepository;
  private final BulkAttendanceCalculationService bulkCalculationService;
  private final TimesheetPeriodService timesheetPeriodService;
  private final PayrollCalculationService payrollCalculationService;
  private final ReportService reportService;

  @GetMapping
  @PreAuthorize("hasAuthority('config:manage')")
  @Operation(summary = "Nhật ký các lần chạy job")
  public ResponsePage<JobExecution, JobExecutionResponse> getAllJobExecutions(
      @ModelAttribute JobExecutionParam jobExecutionParam,
      @PageableDefault(size = 20, sort = "startedAt", direction = Sort.Direction.DESC)
          Pageable pageable) {

    Page<JobExecution> page =
        jobExecutionRepository.findAll(
            ReportSpecifications.jobExecution(
                jobExecutionParam.getJobName(),
                jobExecutionParam.getStatus(),
                jobExecutionParam.getFrom(),
                jobExecutionParam.getTo()),
            pageable);
    return new ResponsePage<>(page, JobExecutionResponse::from);
  }

  @GetMapping("/{id}")
  @PreAuthorize("hasAuthority('config:manage')")
  @Operation(summary = "Chi tiết một lần chạy job")
  public JobExecutionResponse getJobExecutionById(@PathVariable Long id) {
    return jobExecutionRepository
        .findById(id)
        .map(JobExecutionResponse::from)
        .orElseThrow(
            () ->
                new ExceptionOm(
                    ErrorMessageOm.NOT_FOUND, "Không tìm thấy bản ghi job id=" + id));
  }

  @PostMapping("/_recalculate-attendance")
  @PreAuthorize("hasAuthority('timesheet:calculate')")
  @Operation(summary = "Chạy tay job tính công hàng loạt cho một khoảng ngày")
  public BulkAttendanceCalculationService.BulkResult recalculateAttendance(
      @RequestBody @Valid RecalculateDto recalculateDto) {
    return bulkCalculationService.calculateRange(recalculateDto.getFrom(), recalculateDto.getTo());
  }

  @PostMapping("/_build-timesheet-summary")
  @PreAuthorize("hasAuthority('timesheet:calculate')")
  @Operation(summary = "Chạy tay job tổng hợp bảng công tháng")
  public TimesheetPeriodService.PeriodResult buildTimesheetSummary(
      @RequestBody @Valid PeriodRunDto periodRunDto) {
    requireMonth(periodRunDto);
    return timesheetPeriodService.buildSummaries(periodRunDto.getYear(), periodRunDto.getMonth());
  }

  @PostMapping("/_lock-timesheet-period")
  @PreAuthorize("hasAuthority('timesheet:lock')")
  @Operation(summary = "Chốt kỳ công: khoá toàn bộ ngày công trong tháng")
  public TimesheetPeriodService.PeriodResult lockTimesheetPeriod(
      @RequestBody @Valid PeriodRunDto periodRunDto) {
    requireMonth(periodRunDto);
    Long userId = SecurityUtils.currentUserId().orElse(null);
    return timesheetPeriodService.lockPeriod(
        periodRunDto.getYear(), periodRunDto.getMonth(), userId);
  }

  @PostMapping("/_calculate-payroll")
  @PreAuthorize("hasAuthority('payroll:calculate')")
  @Operation(summary = "Chạy tay job tính lương một kỳ")
  public PayrollCalculationService.PayrollResult calculatePayroll(
      @RequestBody @Valid PeriodRunDto periodRunDto) {
    requireMonth(periodRunDto);
    return payrollCalculationService.calculatePeriod(
        periodRunDto.getYear(), periodRunDto.getMonth(), periodRunDto.getStandardWorkDays());
  }

  @PostMapping("/_build-report")
  @PreAuthorize("hasAuthority('config:manage')")
  @Operation(summary = "Dựng báo cáo chuyên cần và lương; bỏ trống month để dựng cả năm")
  public ReportBuildResponse buildReport(@RequestBody @Valid PeriodRunDto periodRunDto) {
    if (periodRunDto.getMonth() == null) {
      return new ReportBuildResponse(
          reportService.buildAttendanceYearly(periodRunDto.getYear()),
          reportService.buildPayrollYearly(periodRunDto.getYear()));
    }
    return new ReportBuildResponse(
        reportService.buildAttendanceMonthly(periodRunDto.getYear(), periodRunDto.getMonth()),
        reportService.buildPayrollMonthly(periodRunDto.getYear(), periodRunDto.getMonth()));
  }

  /** Kết quả dựng báo cáo, gộp cả hai loại để client chỉ gọi một lần. */
  public record ReportBuildResponse(
      ReportService.ReportResult attendance, ReportService.ReportResult payroll) {}

  /** Chạy nhanh chuỗi đầy đủ của một tháng — tiện cho môi trường thử nghiệm. */
  @PostMapping("/_run-month-pipeline")
  @PreAuthorize("hasAuthority('config:manage')")
  @Operation(summary = "Chạy tuần tự: tính công → tổng hợp bảng công → tính lương → dựng báo cáo")
  public MonthPipelineResponse runMonthPipeline(@RequestBody @Valid PeriodRunDto periodRunDto) {
    requireMonth(periodRunDto);
    int year = periodRunDto.getYear();
    int month = periodRunDto.getMonth();
    LocalDate from = TimesheetPeriodService.firstDay(year, month);
    LocalDate to = TimesheetPeriodService.lastDay(year, month);

    var attendance = bulkCalculationService.calculateRange(from, to);
    var summary = timesheetPeriodService.buildSummaries(year, month);
    var payroll = payrollCalculationService.calculatePeriod(
        year, month, periodRunDto.getStandardWorkDays());
    var attendanceReport = reportService.buildAttendanceMonthly(year, month);
    var payrollReport = reportService.buildPayrollMonthly(year, month);

    return new MonthPipelineResponse(attendance, summary, payroll, attendanceReport, payrollReport);
  }

  /** Kết quả từng bước của chuỗi xử lý một tháng. */
  public record MonthPipelineResponse(
      BulkAttendanceCalculationService.BulkResult attendance,
      TimesheetPeriodService.PeriodResult timesheetSummary,
      PayrollCalculationService.PayrollResult payroll,
      ReportService.ReportResult attendanceReport,
      ReportService.ReportResult payrollReport) {}

  private void requireMonth(PeriodRunDto dto) {
    if (dto.getMonth() == null) {
      throw new ExceptionOm(ErrorMessageOm.VALIDATION_FAILED, "Phải truyền month cho thao tác này");
    }
  }
}
