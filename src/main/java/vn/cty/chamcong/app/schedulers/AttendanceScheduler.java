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
import vn.cty.chamcong.domain.services.SimulationService;

/**
 * Các job chạy hằng ngày quanh việc chấm công.
 *
 * <p>Mỗi job đều bọc trong {@link JobExecutionService#run} để ghi nhật ký, và đều mang
 * {@code @SchedulerLock} để khi triển khai nhiều instance chỉ một nơi chạy.
 *
 * <p>Lớp này cố ý mỏng: không chứa một dòng nghiệp vụ nào, chỉ quyết định <b>khi nào</b> gọi và
 * gọi <b>khoảng ngày</b> nào. Toàn bộ phần tính nằm ở tầng service, nhờ vậy chạy tay qua REST
 * và chạy theo lịch đi đúng một đường mã, không có khả năng lệch kết quả.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.scheduler.enabled", havingValue = "true", matchIfMissing = true)
public class AttendanceScheduler {

  public static final String JOB_DAILY_CALC = "DailyCalcJob";
  public static final String JOB_REALTIME_CALC = "RealtimeCalcJob";
  public static final String JOB_SIMULATION_DAILY = "SimulationDailyJob";

  private final BulkAttendanceCalculationService bulkCalculationService;
  private final SimulationService simulationService;
  private final JobExecutionService jobExecutionService;
  private final AppProperties properties;

  /**
   * Tính lại công N ngày gần nhất.
   *
   * <p>Phải quét lùi nhiều ngày chứ không chỉ hôm qua: đơn giải trình và đơn nghỉ thường được
   * duyệt muộn vài ngày, mà mỗi lần duyệt xong thì công của ngày cũ đổi theo. Số ngày lấy từ
   * {@code app.scheduler.recalc-days-back}, mặc định 7.
   */
  @Scheduled(cron = "${app.scheduler.daily-calc-cron:0 30 0 * * *}", zone = "Asia/Ho_Chi_Minh")
  @SchedulerLock(name = JOB_DAILY_CALC, lockAtMostFor = "PT3H", lockAtLeastFor = "PT30S")
  public void runDailyCalc() {
    int daysBack = properties.getScheduler().getRecalcDaysBack();
    LocalDate today = LocalDate.now(properties.zoneId());
    LocalDate from = today.minusDays(Math.max(1, daysBack));
    LocalDate to = today.minusDays(1);

    jobExecutionService.run(
        JOB_DAILY_CALC,
        "{\"from\":\"%s\",\"to\":\"%s\"}".formatted(from, to),
        execution -> {
          var result = bulkCalculationService.calculateRange(from, to);
          return JobExecutionService.JobOutcome.of(
              result.calculated(),
              result.failed(),
              "Tính lại %s → %s: %d bản ghi, %d ngày đã khoá bỏ qua"
                  .formatted(from, to, result.calculated(), result.lockedSkipped()));
        });
  }

  /**
   * Tính công của chính ngày hôm nay để nhân viên mở ứng dụng là thấy ngay.
   *
   * <p>Chạy dày (mặc định 15 phút) nên chỉ xử lý đúng một ngày; nếu quét lùi ở đây thì mỗi lần
   * chạy sẽ đụng lại toàn bộ dữ liệu tuần trước một cách vô ích.
   */
  @Scheduled(cron = "${app.scheduler.realtime-calc-cron:0 */15 * * * *}", zone = "Asia/Ho_Chi_Minh")
  @SchedulerLock(name = JOB_REALTIME_CALC, lockAtMostFor = "PT10M", lockAtLeastFor = "PT10S")
  public void runRealtimeCalc() {
    LocalDate today = LocalDate.now(properties.zoneId());

    jobExecutionService.run(
        JOB_REALTIME_CALC,
        "{\"date\":\"%s\"}".formatted(today),
        execution -> {
          var result = bulkCalculationService.calculateDay(today);
          return JobExecutionService.JobOutcome.of(
              result.calculated(), result.failed(), "Tính công trong ngày " + today);
        });
  }

  /**
   * Sinh punch mô phỏng cho ngày hôm trước — chỉ chạy khi bật cờ mô phỏng.
   *
   * <p>Dùng cho môi trường thử nghiệm cần dữ liệu mới mỗi ngày mà không có máy chấm công thật.
   */
  @Scheduled(cron = "${app.scheduler.simulation-daily-cron:0 5 0 * * *}", zone = "Asia/Ho_Chi_Minh")
  @SchedulerLock(name = JOB_SIMULATION_DAILY, lockAtMostFor = "PT1H", lockAtLeastFor = "PT30S")
  public void runSimulationDaily() {
    if (!properties.getSimulation().isEnabled()) {
      return;
    }
    LocalDate yesterday = LocalDate.now(properties.zoneId()).minusDays(1);

    jobExecutionService.run(
        JOB_SIMULATION_DAILY,
        "{\"date\":\"%s\"}".formatted(yesterday),
        execution -> {
          var summary = simulationService.generateDay(yesterday);
          return JobExecutionService.JobOutcome.of(
              summary.totalRows(),
              "Sinh %d phân ca, %d punch cho ngày %s"
                  .formatted(summary.rostersCreated(), summary.punchesCreated(), yesterday));
        });
  }
}
