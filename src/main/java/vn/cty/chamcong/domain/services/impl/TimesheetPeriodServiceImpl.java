package vn.cty.chamcong.domain.services.impl;

import java.time.LocalDate;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.cty.chamcong.config.AppProperties;
import vn.cty.chamcong.domain.services.TimesheetPeriodService;

/**
 * Tổng hợp kỳ công bằng SQL tập hợp.
 *
 * <p>Toàn bộ phép cộng dồn thực hiện ngay trong PostgreSQL bằng một câu
 * {@code INSERT ... SELECT ... GROUP BY}. Kéo 60.000 dòng công của 2.000 nhân viên lên JVM để
 * cộng lại là lãng phí: cùng phép tính đó database làm nhanh hơn nhiều lần và không tốn bộ nhớ.
 *
 * <p>Ở đây không có luật nghiệp vụ nào — chỉ là cộng dồn những con số mà
 * {@code DailyCalculator} đã tính xong ở tầng ngày.
 */
@Slf4j
@Service
public class TimesheetPeriodServiceImpl implements TimesheetPeriodService {

  private static final String SQL_FIND_PERIOD =
      "SELECT id FROM att.timesheet_period WHERE company_id = ? AND period_code = ?";

  private static final String SQL_INSERT_PERIOD =
      "INSERT INTO att.timesheet_period (company_id, period_code, from_date, to_date, status) "
          + "VALUES (?, ?, ?, ?, 'OPEN') "
          + "ON CONFLICT (company_id, period_code) DO NOTHING";

  /**
   * Tổng hợp một kỳ. Quy ước đếm:
   *
   * <ul>
   *   <li>{@code scheduled_days} — số ngày có phân ca làm việc, không tính nghỉ tuần và lễ
   *   <li>{@code late_count} — đếm theo NGÀY có đi muộn, không phải tổng số phút
   *   <li>{@code paid_leave_days} — nghỉ có lương lấy từ {@code leave_day_value} khi loại nghỉ
   *       được tính là ngày công
   * </ul>
   */
  private static final String SQL_BUILD_SUMMARY =
      """
      INSERT INTO att.timesheet_summary (
          period_id, employee_id, department_id,
          standard_work_days, actual_work_days,
          paid_leave_days, unpaid_leave_days, insurance_leave_days, holiday_paid_days,
          absent_days, business_trip_days,
          work_minutes, late_count, late_minutes, early_leave_count, early_leave_minutes,
          missing_punch_count, night_minutes,
          ot_weekday_minutes, ot_weekly_rest_minutes, ot_holiday_minutes,
          ot_night_minutes, ot_total_minutes,
          status, calculated_at)
      SELECT
          ?                                                            AS period_id,
          ad.employee_id,
          MAX(ad.department_id)                                        AS department_id,
          COUNT(*) FILTER (WHERE ad.day_type = 'WORKING')              AS standard_work_days,
          COALESCE(SUM(ad.work_day_value), 0)                          AS actual_work_days,
          COALESCE(SUM(ad.leave_day_value) FILTER (
              WHERE lt.is_paid IS TRUE), 0)                            AS paid_leave_days,
          COALESCE(SUM(ad.leave_day_value) FILTER (
              WHERE lt.is_paid IS FALSE), 0)                           AS unpaid_leave_days,
          COALESCE(SUM(ad.leave_day_value) FILTER (
              WHERE lt.paid_by_insurance IS TRUE), 0)                  AS insurance_leave_days,
          COUNT(*) FILTER (WHERE ad.day_type = 'HOLIDAY')              AS holiday_paid_days,
          COUNT(*) FILTER (WHERE ad.status = 'ABSENT')                 AS absent_days,
          COUNT(*) FILTER (WHERE ad.status = 'BUSINESS_TRIP')          AS business_trip_days,
          COALESCE(SUM(ad.work_minutes), 0)                            AS work_minutes,
          COUNT(*) FILTER (WHERE ad.late_minutes > 0)                  AS late_count,
          COALESCE(SUM(ad.late_minutes), 0)                            AS late_minutes,
          COUNT(*) FILTER (WHERE ad.early_leave_minutes > 0)           AS early_leave_count,
          COALESCE(SUM(ad.early_leave_minutes), 0)                     AS early_leave_minutes,
          COUNT(*) FILTER (WHERE ad.status = 'MISSING_PUNCH')          AS missing_punch_count,
          COALESCE(SUM(ad.night_minutes), 0)                           AS night_minutes,
          COALESCE(SUM(ad.ot_weekday_minutes), 0)                      AS ot_weekday_minutes,
          COALESCE(SUM(ad.ot_weekly_rest_minutes), 0)                  AS ot_weekly_rest_minutes,
          COALESCE(SUM(ad.ot_holiday_minutes), 0)                      AS ot_holiday_minutes,
          COALESCE(SUM(ad.ot_night_minutes), 0)                        AS ot_night_minutes,
          COALESCE(SUM(ad.ot_total_minutes), 0)                        AS ot_total_minutes,
          'DRAFT'                                                      AS status,
          now()                                                        AS calculated_at
      FROM att.attendance_daily ad
      LEFT JOIN att.leave_type lt ON lt.id = ad.leave_type_id
      WHERE ad.company_id = ? AND ad.work_date BETWEEN ? AND ?
      GROUP BY ad.employee_id
      ON CONFLICT (period_id, employee_id) DO UPDATE SET
          department_id          = EXCLUDED.department_id,
          standard_work_days     = EXCLUDED.standard_work_days,
          actual_work_days       = EXCLUDED.actual_work_days,
          paid_leave_days        = EXCLUDED.paid_leave_days,
          unpaid_leave_days      = EXCLUDED.unpaid_leave_days,
          insurance_leave_days   = EXCLUDED.insurance_leave_days,
          holiday_paid_days      = EXCLUDED.holiday_paid_days,
          absent_days            = EXCLUDED.absent_days,
          business_trip_days     = EXCLUDED.business_trip_days,
          work_minutes           = EXCLUDED.work_minutes,
          late_count             = EXCLUDED.late_count,
          late_minutes           = EXCLUDED.late_minutes,
          early_leave_count      = EXCLUDED.early_leave_count,
          early_leave_minutes    = EXCLUDED.early_leave_minutes,
          missing_punch_count    = EXCLUDED.missing_punch_count,
          night_minutes          = EXCLUDED.night_minutes,
          ot_weekday_minutes     = EXCLUDED.ot_weekday_minutes,
          ot_weekly_rest_minutes = EXCLUDED.ot_weekly_rest_minutes,
          ot_holiday_minutes     = EXCLUDED.ot_holiday_minutes,
          ot_night_minutes       = EXCLUDED.ot_night_minutes,
          ot_total_minutes       = EXCLUDED.ot_total_minutes,
          calculated_at          = now()
      """;

  private static final String SQL_MARK_CALCULATED =
      "UPDATE att.timesheet_period SET status = 'REVIEW', calculated_at = now() "
          + "WHERE id = ? AND status IN ('OPEN','CALCULATING','REVIEW')";

  private static final String SQL_LOCK_DAILY =
      "UPDATE att.attendance_daily SET is_locked = TRUE, updated_at = now() "
          + "WHERE company_id = ? AND work_date BETWEEN ? AND ? AND is_locked = FALSE";

  private static final String SQL_LOCK_PERIOD =
      "UPDATE att.timesheet_period SET status = 'LOCKED', locked_at = now(), locked_by = ? "
          + "WHERE id = ? AND status <> 'CLOSED'";

  private static final String SQL_COUNT_SUMMARY =
      "SELECT COUNT(*) FROM att.timesheet_summary WHERE period_id = ?";

  private final JdbcTemplate jdbcTemplate;
  private final AppProperties properties;

  public TimesheetPeriodServiceImpl(JdbcTemplate jdbcTemplate, AppProperties properties) {
    this.jdbcTemplate = jdbcTemplate;
    this.properties = properties;
  }

  @Override
  @Transactional
  public Long openPeriod(int year, int month) {
    Long companyId = properties.getDefaultCompanyId();
    String code = TimesheetPeriodService.periodCode(year, month);

    jdbcTemplate.update(
        SQL_INSERT_PERIOD,
        companyId,
        code,
        java.sql.Date.valueOf(TimesheetPeriodService.firstDay(year, month)),
        java.sql.Date.valueOf(TimesheetPeriodService.lastDay(year, month)));

    return jdbcTemplate.queryForObject(SQL_FIND_PERIOD, Long.class, companyId, code);
  }

  @Override
  @Transactional
  public PeriodResult buildSummaries(int year, int month) {
    long startNanos = System.nanoTime();
    Long companyId = properties.getDefaultCompanyId();
    Long periodId = openPeriod(year, month);
    LocalDate from = TimesheetPeriodService.firstDay(year, month);
    LocalDate to = TimesheetPeriodService.lastDay(year, month);

    int affected =
        jdbcTemplate.update(
            SQL_BUILD_SUMMARY,
            periodId,
            companyId,
            java.sql.Date.valueOf(from),
            java.sql.Date.valueOf(to));
    jdbcTemplate.update(SQL_MARK_CALCULATED, periodId);

    Integer total = jdbcTemplate.queryForObject(SQL_COUNT_SUMMARY, Integer.class, periodId);
    log.info(
        "Tổng hợp kỳ công {}: {} dòng ghi, {} nhân viên trong kỳ, {} ms",
        TimesheetPeriodService.periodCode(year, month),
        affected,
        total,
        (System.nanoTime() - startNanos) / 1_000_000);

    return new PeriodResult(
        periodId,
        TimesheetPeriodService.periodCode(year, month),
        total == null ? 0 : total,
        0,
        "REVIEW");
  }

  @Override
  @Transactional
  public PeriodResult lockPeriod(int year, int month, Long lockedBy) {
    Long companyId = properties.getDefaultCompanyId();
    Long periodId = openPeriod(year, month);
    LocalDate from = TimesheetPeriodService.firstDay(year, month);
    LocalDate to = TimesheetPeriodService.lastDay(year, month);

    int lockedDays =
        jdbcTemplate.update(
            SQL_LOCK_DAILY, companyId, java.sql.Date.valueOf(from), java.sql.Date.valueOf(to));
    jdbcTemplate.update(SQL_LOCK_PERIOD, lockedBy, periodId);

    Integer total = jdbcTemplate.queryForObject(SQL_COUNT_SUMMARY, Integer.class, periodId);
    log.info(
        "Đã chốt kỳ công {} — khoá {} ngày công",
        TimesheetPeriodService.periodCode(year, month), lockedDays);

    return new PeriodResult(
        periodId,
        TimesheetPeriodService.periodCode(year, month),
        total == null ? 0 : total,
        lockedDays,
        "LOCKED");
  }
}
