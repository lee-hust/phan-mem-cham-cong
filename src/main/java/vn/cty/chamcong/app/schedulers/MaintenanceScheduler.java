package vn.cty.chamcong.app.schedulers;

import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import vn.cty.chamcong.config.AppProperties;
import vn.cty.chamcong.domain.services.JobExecutionService;

/**
 * Job bảo trì hạ tầng dữ liệu.
 *
 * <p>Bảng {@code att.raw_punch} phân mảnh theo tháng. Thiếu partition thì bản ghi rơi vào
 * partition mặc định — không mất dữ liệu nhưng truy vấn chậm dần và về sau tách ra rất khó.
 * Job này tạo trước partition ba tháng tới, đủ dư dả để không bao giờ chạm tới trường hợp đó.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.scheduler.enabled", havingValue = "true", matchIfMissing = true)
public class MaintenanceScheduler {

  public static final String JOB_PARTITION_MAINTENANCE = "PartitionMaintenanceJob";
  public static final String JOB_STALE_JOB_CLEANUP = "StaleJobCleanupJob";

  private static final int MONTHS_AHEAD = 3;
  private static final int STALE_JOB_MINUTES = 360;

  private final JdbcTemplate jdbcTemplate;
  private final JobExecutionService jobExecutionService;
  private final AppProperties properties;

  /** Tạo sẵn partition cho ba tháng tới. Hàm SQL đã tự bỏ qua partition đã tồn tại. */
  @Scheduled(cron = "${app.scheduler.partition-maintenance-cron:0 0 2 1 * *}",
      zone = "Asia/Ho_Chi_Minh")
  @SchedulerLock(name = JOB_PARTITION_MAINTENANCE, lockAtMostFor = "PT30M", lockAtLeastFor = "PT10S")
  public void runPartitionMaintenance() {
    LocalDate today = LocalDate.now(properties.zoneId());

    jobExecutionService.run(
        JOB_PARTITION_MAINTENANCE,
        "{\"monthsAhead\":%d}".formatted(MONTHS_AHEAD),
        execution -> {
          StringBuilder created = new StringBuilder();
          for (int i = 0; i <= MONTHS_AHEAD; i++) {
            LocalDate target = today.plusMonths(i);
            String result =
                jdbcTemplate.queryForObject(
                    "SELECT att.create_raw_punch_partition(?, ?)",
                    String.class, target.getYear(), target.getMonthValue());
            created.append(result).append("; ");
          }
          return JobExecutionService.JobOutcome.of(MONTHS_AHEAD + 1, created.toString().trim());
        });
  }

  /**
   * Dọn các bản ghi job treo ở trạng thái RUNNING.
   *
   * <p>Ứng dụng bị kill giữa lúc job đang chạy sẽ để lại bản ghi RUNNING vĩnh viễn, khiến bảng
   * nhật ký trông như luôn có job đang chạy và mọi cảnh báo dựa trên đó thành vô nghĩa.
   */
  @Scheduled(cron = "0 15 * * * *", zone = "Asia/Ho_Chi_Minh")
  @SchedulerLock(name = JOB_STALE_JOB_CLEANUP, lockAtMostFor = "PT5M", lockAtLeastFor = "PT10S")
  public void runStaleJobCleanup() {
    jobExecutionService.run(
        JOB_STALE_JOB_CLEANUP,
        "{\"olderThanMinutes\":%d}".formatted(STALE_JOB_MINUTES),
        execution -> {
          int cleaned = jobExecutionService.markStaleAsFailed(STALE_JOB_MINUTES);
          if (cleaned > 0) {
            log.warn("Đã dọn {} bản ghi job treo quá {} phút", cleaned, STALE_JOB_MINUTES);
          }
          return JobExecutionService.JobOutcome.of(
              cleaned, "Đã đánh dấu FAILED cho %d bản ghi treo".formatted(cleaned));
        });
  }
}
