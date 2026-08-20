package vn.cty.chamcong.app.schedulers;

import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import vn.cty.chamcong.config.AppProperties;
import vn.cty.chamcong.domain.services.BulkAttendanceCalculationService;
import vn.cty.chamcong.domain.services.JobExecutionService;
import vn.cty.chamcong.domain.services.PayrollCalculationService;
import vn.cty.chamcong.domain.services.ReportService;
import vn.cty.chamcong.domain.services.TimesheetPeriodService;

/**
 * Các job chạy đầu tháng và đầu năm: chốt kỳ công, tính lương, dựng báo cáo thống kê.
 *
 * <p>Thứ tự trong tháng là bắt buộc và không được đảo:
 *
 * <ol>
 *   <li>Tổng hợp bảng công tháng trước → {@code att.timesheet_summary}
 *   <li>Tính lương từ bảng công đã tổng hợp → {@code pay.payslip}
 *   <li>Dựng báo cáo chuyên cần và báo cáo lương từ hai nguồn trên
 * </ol>
 *
 * <p>Vì thế job báo cáo (02:30) chạy sau job chốt kỳ (02:00) một khoảng đủ rộng. Chúng là hai
 * job riêng chứ không gộp làm một, để khi tính lương lỗi thì báo cáo chuyên cần vẫn dựng được.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.scheduler.enabled", havingValue = "true", matchIfMissing = true)
public class ReportScheduler {

  public static final String JOB_MONTHLY_CLOSING = "MonthlyClosingJob";
  public static final String JOB_MONTHLY_REPORT = "MonthlyReportJob";
  public static final String JOB_YEARLY_REPORT = "YearlyReportJob";

  private final BulkAttendanceCalculationService bulkCalculationService;
  private final TimesheetPeriodService timesheetPeriodService;
  private final PayrollCalculationService payrollCalculationService;
  private final ReportService reportService;
  private final JobExecutionService jobExecutionService;
  private final AppProperties properties;

  /**
   * Đầu tháng: tính lại công cả tháng trước, tổng hợp bảng công, rồi tính lương.
   *
   * <p>Bước tính lại cả tháng là bắt buộc, không được bỏ. {@code DailyCalcJob} chỉ quét lùi
   * bảy ngày; nếu ứng dụng ngừng vài ngày giữa tháng, hoặc dữ liệu chấm công được nhập bù về
   * sau, thì những ngày đó chưa từng được tính. Tổng hợp thẳng khi ấy sẽ chốt kỳ bằng số liệu
   * thiếu và <b>không có gì cảnh báo</b> — bảng lương sai mà mọi job đều báo SUCCESS.
   *
   * <p>Chi phí là tính lại khoảng 60.000 ngày công cho 2.000 nhân viên, mất vài chục giây.
   * Rẻ hơn nhiều so với một kỳ lương sai.
   */
  @Scheduled(cron = "${app.scheduler.monthly-closing-cron:0 0 2 1 * *}", zone = "Asia/Ho_Chi_Minh")
  @SchedulerLock(name = JOB_MONTHLY_CLOSING, lockAtMostFor = "PT4H", lockAtLeastFor = "PT1M")
  public void runMonthlyClosing() {
    LocalDate previous = LocalDate.now(properties.zoneId()).minusMonths(1);
    int year = previous.getYear();
    int month = previous.getMonthValue();

    jobExecutionService.run(
        JOB_MONTHLY_CLOSING,
        "{\"year\":%d,\"month\":%d}".formatted(year, month),
        execution -> {
          var attendance =
              bulkCalculationService.calculateRange(
                  TimesheetPeriodService.firstDay(year, month),
                  TimesheetPeriodService.lastDay(year, month));
          var summary = timesheetPeriodService.buildSummaries(year, month);
          var payroll = payrollCalculationService.calculatePeriod(year, month, null);
          return JobExecutionService.JobOutcome.of(
              summary.summaryCount() + payroll.payslipCount(),
              attendance.failed(),
              "Kỳ %s: tính lại %d ngày công (%d lỗi, %d đã khoá), %d dòng bảng công, %d phiếu lương, tổng net %s"
                  .formatted(summary.periodCode(), attendance.calculated(), attendance.failed(),
                      attendance.lockedSkipped(), summary.summaryCount(),
                      payroll.payslipCount(), payroll.totalNet()));
        });
  }

  /** Đầu tháng: dựng báo cáo chuyên cần và báo cáo lương của tháng trước ở cả ba cấp. */
  @Scheduled(cron = "${app.scheduler.monthly-report-cron:0 30 2 1 * *}", zone = "Asia/Ho_Chi_Minh")
  @SchedulerLock(name = JOB_MONTHLY_REPORT, lockAtMostFor = "PT2H", lockAtLeastFor = "PT1M")
  public void runMonthlyReport() {
    LocalDate previous = LocalDate.now(properties.zoneId()).minusMonths(1);
    int year = previous.getYear();
    int month = previous.getMonthValue();

    jobExecutionService.run(
        JOB_MONTHLY_REPORT,
        "{\"year\":%d,\"month\":%d}".formatted(year, month),
        execution -> {
          var attendance = reportService.buildAttendanceMonthly(year, month);
          var payroll = reportService.buildPayrollMonthly(year, month);
          return JobExecutionService.JobOutcome.of(
              attendance.total() + payroll.total(),
              "Tháng %s: %d dòng chuyên cần, %d dòng lương"
                  .formatted(attendance.periodKey(), attendance.total(), payroll.total()));
        });
  }

  /**
   * Đầu năm: dựng báo cáo cả năm vừa kết thúc.
   *
   * <p>Tính thẳng từ bảng công và phiếu lương chứ không cộng lại mười hai báo cáo tháng — cộng
   * lại sẽ đếm trùng số nhân viên và làm sai mọi tỷ lệ.
   */
  @Scheduled(cron = "${app.scheduler.yearly-report-cron:0 0 3 1 1 *}", zone = "Asia/Ho_Chi_Minh")
  @SchedulerLock(name = JOB_YEARLY_REPORT, lockAtMostFor = "PT6H", lockAtLeastFor = "PT1M")
  public void runYearlyReport() {
    int year = LocalDate.now(properties.zoneId()).minusYears(1).getYear();

    jobExecutionService.run(
        JOB_YEARLY_REPORT,
        "{\"year\":%d}".formatted(year),
        execution -> {
          var attendance = reportService.buildAttendanceYearly(year);
          var payroll = reportService.buildPayrollYearly(year);
          return JobExecutionService.JobOutcome.of(
              attendance.total() + payroll.total(),
              "Năm %d: %d dòng chuyên cần, %d dòng lương"
                  .formatted(year, attendance.total(), payroll.total()));
        });
  }
}
