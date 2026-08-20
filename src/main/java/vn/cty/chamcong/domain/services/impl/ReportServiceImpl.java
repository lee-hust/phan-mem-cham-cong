package vn.cty.chamcong.domain.services.impl;

import java.time.LocalDate;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.cty.chamcong.config.AppProperties;
import vn.cty.chamcong.domain.enums.ReportPeriodType;
import vn.cty.chamcong.domain.services.ReportService;

/**
 * Tổng hợp báo cáo bằng SQL tập hợp.
 *
 * <p>Ba câu lệnh cho ba cấp, dùng chung một khối chỉ tiêu. Có thể gộp thành một câu bằng
 * {@code GROUPING SETS}, nhưng khi đó phải suy ra {@code scope_type} và {@code scope_id} từ
 * {@code GROUPING()} — khó đọc và khó kiểm chứng hơn nhiều so với lợi ích tiết kiệm được.
 *
 * <p>Các tỷ lệ dẫn xuất được tính ngay trong SQL và lưu sẵn. Nếu để tính lúc đọc thì mỗi lần
 * xếp hạng phòng ban lại phải quét toàn bộ bảng — trong khi con số đó không đổi sau khi chốt kỳ.
 *
 * <p>Báo cáo năm tính THẲNG từ bảng công chứ không cộng lại mười hai dòng báo cáo tháng: cộng
 * lại sẽ sai ở {@code employee_count} (một người làm cả năm bị đếm mười hai lần) và ở mọi tỷ lệ.
 */
@Slf4j
@Service
public class ReportServiceImpl implements ReportService {

  // ------------------------------------------------------------------
  // Báo cáo chuyên cần
  // ------------------------------------------------------------------

  /**
   * Khối chỉ tiêu dùng chung cho cả ba cấp.
   *
   * <p>Các tham số theo thứ tự: scope_type, scope_id, scope_code, scope_name, department_id,
   * period_type, period_key, period_year, period_month, from_date, to_date, calendar_days.
   */
  private static final String ATT_METRICS =
      """
          COUNT(DISTINCT ad.employee_id)                                  AS employee_count,
          COALESCE(SUM(CASE WHEN ad.day_type = 'WORKING' THEN 1 ELSE 0 END), 0) AS scheduled_days,
          COALESCE(SUM(ad.work_day_value), 0)                             AS actual_work_days,
          COALESCE(SUM(CASE WHEN ad.status = 'ABSENT' THEN 1 ELSE 0 END), 0)    AS absent_days,
          COALESCE(SUM(CASE WHEN lt.is_paid IS TRUE  THEN ad.leave_day_value ELSE 0 END), 0) AS leave_paid_days,
          COALESCE(SUM(CASE WHEN lt.is_paid IS FALSE THEN ad.leave_day_value ELSE 0 END), 0) AS leave_unpaid_days,
          COALESCE(SUM(CASE WHEN ad.day_type = 'HOLIDAY'     THEN 1 ELSE 0 END), 0) AS holiday_days,
          COALESCE(SUM(CASE WHEN ad.day_type = 'WEEKLY_REST' THEN 1 ELSE 0 END), 0) AS weekly_rest_days,
          COALESCE(SUM(ad.work_minutes), 0)                               AS work_minutes,
          COALESCE(SUM(ad.paid_minutes), 0)                               AS paid_minutes,
          COALESCE(SUM(ad.night_minutes), 0)                              AS night_minutes,
          COALESCE(SUM(CASE WHEN ad.late_minutes > 0 THEN 1 ELSE 0 END), 0)        AS late_count,
          COALESCE(SUM(ad.late_minutes), 0)                               AS late_minutes,
          COALESCE(SUM(CASE WHEN ad.early_leave_minutes > 0 THEN 1 ELSE 0 END), 0) AS early_leave_count,
          COALESCE(SUM(ad.early_leave_minutes), 0)                        AS early_leave_minutes,
          COALESCE(SUM(CASE WHEN ad.status = 'MISSING_PUNCH' THEN 1 ELSE 0 END), 0) AS missing_punch_count,
          COALESCE(SUM(CASE WHEN ad.status = 'ABSENT' THEN 1 ELSE 0 END), 0)       AS absent_count,
          COALESCE(SUM(CASE WHEN ad.has_violation THEN 1 ELSE 0 END), 0)  AS violation_count,
          COALESCE(SUM(ad.ot_weekday_minutes), 0)                         AS ot_weekday_minutes,
          COALESCE(SUM(ad.ot_weekly_rest_minutes), 0)                     AS ot_weekly_rest_minutes,
          COALESCE(SUM(ad.ot_holiday_minutes), 0)                         AS ot_holiday_minutes,
          COALESCE(SUM(ad.ot_night_minutes), 0)                           AS ot_night_minutes,
          COALESCE(SUM(ad.ot_total_minutes), 0)                           AS ot_total_minutes,
          -- Tỷ lệ: mẫu số bằng 0 thì trả 0 chứ không để phép chia lỗi
          CASE WHEN SUM(CASE WHEN ad.day_type = 'WORKING' THEN 1 ELSE 0 END) > 0
               THEN ROUND(SUM(ad.work_day_value)
                    / SUM(CASE WHEN ad.day_type = 'WORKING' THEN 1 ELSE 0 END), 4)
               ELSE 0 END                                                 AS attendance_rate,
          CASE WHEN SUM(CASE WHEN ad.day_type = 'WORKING' THEN 1 ELSE 0 END) > 0
               THEN ROUND(SUM(CASE WHEN ad.late_minutes > 0 THEN 1 ELSE 0 END)::NUMERIC
                    / SUM(CASE WHEN ad.day_type = 'WORKING' THEN 1 ELSE 0 END), 4)
               ELSE 0 END                                                 AS late_rate,
          CASE WHEN SUM(CASE WHEN ad.day_type = 'WORKING' THEN 1 ELSE 0 END) > 0
               THEN ROUND(SUM(CASE WHEN ad.status = 'ABSENT' THEN 1 ELSE 0 END)::NUMERIC
                    / SUM(CASE WHEN ad.day_type = 'WORKING' THEN 1 ELSE 0 END), 4)
               ELSE 0 END                                                 AS absence_rate,
          CASE WHEN SUM(CASE WHEN ad.late_minutes > 0 THEN 1 ELSE 0 END) > 0
               THEN ROUND(SUM(ad.late_minutes)::NUMERIC
                    / SUM(CASE WHEN ad.late_minutes > 0 THEN 1 ELSE 0 END), 2)
               ELSE 0 END                                                 AS avg_late_minutes,
          COUNT(*)                                                        AS source_row_count,
          now()                                                           AS calculated_at
      """;

  private static final String ATT_COLUMNS =
      """
      INSERT INTO att.report_attendance (
          company_id, scope_type, scope_id, scope_code, scope_name, department_id,
          period_type, period_key, period_year, period_month, from_date, to_date, calendar_days,
          employee_count, scheduled_days, actual_work_days, absent_days,
          leave_paid_days, leave_unpaid_days, holiday_days, weekly_rest_days,
          work_minutes, paid_minutes, night_minutes,
          late_count, late_minutes, early_leave_count, early_leave_minutes,
          missing_punch_count, absent_count, violation_count,
          ot_weekday_minutes, ot_weekly_rest_minutes, ot_holiday_minutes,
          ot_night_minutes, ot_total_minutes,
          attendance_rate, late_rate, absence_rate, avg_late_minutes,
          source_row_count, calculated_at)
      """;

  private static final String SQL_ATT_EMPLOYEE =
      ATT_COLUMNS
          + "SELECT ad.company_id, 'EMPLOYEE', ad.employee_id, e.employee_code, e.full_name, "
          + "MAX(ad.department_id), ?, ?, ?, ?, ?, ?, ?,\n"
          + ATT_METRICS
          + """
          FROM att.attendance_daily ad
          JOIN org.employee e ON e.id = ad.employee_id
          LEFT JOIN att.leave_type lt ON lt.id = ad.leave_type_id
          WHERE ad.company_id = ? AND ad.work_date BETWEEN ? AND ?
          GROUP BY ad.company_id, ad.employee_id, e.employee_code, e.full_name
          """;

  /**
   * Cấp phòng ban dùng LEFT JOIN và gom nhân viên chưa có phòng ban vào nhóm {@code scope_id = 0}.
   *
   * <p>{@code att.attendance_daily.department_id} cho phép NULL. Dùng INNER JOIN thì những dòng
   * đó bị loại lặng lẽ, và tổng toàn công ty không còn bằng tổng các phòng ban — người đọc báo
   * cáo cộng tay lại sẽ thấy lệch mà không hiểu vì sao. Gom thành một nhóm hiện rõ thì vừa
   * đối soát được, vừa lộ ra ngay là đang có hồ sơ thiếu phòng ban cần dọn.
   */
  private static final String SQL_ATT_DEPARTMENT =
      ATT_COLUMNS
          + "SELECT ad.company_id, 'DEPARTMENT', COALESCE(ad.department_id, 0), "
          + "COALESCE(d.code, '(CHUA_PHAN)'), COALESCE(d.name, '(Chưa phân phòng ban)'), "
          + "ad.department_id, ?, ?, ?, ?, ?, ?, ?,\n"
          + ATT_METRICS
          + """
          FROM att.attendance_daily ad
          LEFT JOIN org.department d ON d.id = ad.department_id
          LEFT JOIN att.leave_type lt ON lt.id = ad.leave_type_id
          WHERE ad.company_id = ? AND ad.work_date BETWEEN ? AND ?
          GROUP BY ad.company_id, ad.department_id, d.code, d.name
          """;

  private static final String SQL_ATT_COMPANY =
      ATT_COLUMNS
          + "SELECT ad.company_id, 'COMPANY', 0, c.code, c.name, NULL, ?, ?, ?, ?, ?, ?, ?,\n"
          + ATT_METRICS
          + """
          FROM att.attendance_daily ad
          JOIN org.company c ON c.id = ad.company_id
          LEFT JOIN att.leave_type lt ON lt.id = ad.leave_type_id
          WHERE ad.company_id = ? AND ad.work_date BETWEEN ? AND ?
          GROUP BY ad.company_id, c.code, c.name
          """;

  private static final String SQL_ATT_DELETE =
      "DELETE FROM att.report_attendance WHERE company_id = ? AND period_type = ? AND period_key = ?";

  // ------------------------------------------------------------------
  // Báo cáo lương
  // ------------------------------------------------------------------

  private static final String PAY_METRICS =
      """
          COUNT(DISTINCT ps.employee_id)                       AS employee_count,
          COUNT(*)                                             AS payslip_count,
          COALESCE(SUM(ps.actual_work_days), 0)                AS total_actual_work_days,
          COALESCE(SUM(ps.paid_leave_days), 0)                 AS total_paid_leave_days,
          COALESCE(SUM(ps.unpaid_leave_days), 0)               AS total_unpaid_leave_days,
          COALESCE(SUM(ps.ot_weekday_minutes + ps.ot_weekly_rest_minutes
                     + ps.ot_holiday_minutes + ps.ot_night_minutes), 0) AS total_ot_minutes,
          COALESCE(SUM(ps.base_salary), 0)                     AS total_base_salary,
          COALESCE(SUM(ps.salary_by_workday), 0)               AS total_salary_by_workday,
          COALESCE(SUM(ps.ot_amount), 0)                       AS total_ot_amount,
          COALESCE(SUM(ps.allowance_taxable + ps.allowance_non_taxable), 0) AS total_allowance,
          COALESCE(SUM(ps.bonus_amount), 0)                    AS total_bonus,
          COALESCE(SUM(ps.gross_income), 0)                    AS total_gross,
          COALESCE(SUM(ps.insurance_employee_total), 0)        AS total_insurance_employee,
          COALESCE(SUM(ps.insurance_employer_total), 0)        AS total_insurance_employer,
          COALESCE(SUM(ps.union_fee), 0)                       AS total_union_fee,
          COALESCE(SUM(ps.taxable_income), 0)                  AS total_taxable_income,
          COALESCE(SUM(ps.pit_amount), 0)                      AS total_pit,
          COALESCE(SUM(ps.other_deduction + ps.advance_amount), 0) AS total_other_deduction,
          COALESCE(SUM(ps.net_income), 0)                      AS total_net,
          COALESCE(ROUND(AVG(ps.gross_income), 2), 0)          AS avg_gross,
          COALESCE(ROUND(AVG(ps.net_income), 2), 0)            AS avg_net,
          COALESCE(MIN(ps.net_income), 0)                      AS min_net,
          COALESCE(MAX(ps.net_income), 0)                      AS max_net,
          COALESCE(ROUND((PERCENTILE_CONT(0.5)
              WITHIN GROUP (ORDER BY ps.net_income))::NUMERIC, 2), 0) AS median_net,
          COALESCE(SUM(ps.gross_income + ps.insurance_employer_total), 0) AS total_employer_cost,
          now()                                                AS calculated_at
      """;

  private static final String PAY_COLUMNS =
      """
      INSERT INTO pay.report_payroll (
          company_id, scope_type, scope_id, scope_code, scope_name, department_id,
          period_type, period_key, period_year, period_month, from_date, to_date,
          employee_count, payslip_count,
          total_actual_work_days, total_paid_leave_days, total_unpaid_leave_days, total_ot_minutes,
          total_base_salary, total_salary_by_workday, total_ot_amount, total_allowance, total_bonus,
          total_gross, total_insurance_employee, total_insurance_employer, total_union_fee,
          total_taxable_income, total_pit, total_other_deduction, total_net,
          avg_gross, avg_net, min_net, max_net, median_net, total_employer_cost, calculated_at)
      """;

  private static final String SQL_PAY_EMPLOYEE =
      PAY_COLUMNS
          + "SELECT pp.company_id, 'EMPLOYEE', ps.employee_id, e.employee_code, e.full_name, "
          + "MAX(ps.department_id), ?, ?, ?, ?, ?, ?,\n"
          + PAY_METRICS
          + """
          FROM pay.payslip ps
          JOIN pay.payroll_period pp ON pp.id = ps.payroll_period_id
          JOIN org.employee e ON e.id = ps.employee_id
          WHERE pp.company_id = ? AND pp.from_date >= ? AND pp.to_date <= ?
          GROUP BY pp.company_id, ps.employee_id, e.employee_code, e.full_name
          """;

  /** Cùng lý do như {@code SQL_ATT_DEPARTMENT}: không được để rơi phiếu lương thiếu phòng ban. */
  private static final String SQL_PAY_DEPARTMENT =
      PAY_COLUMNS
          + "SELECT pp.company_id, 'DEPARTMENT', COALESCE(ps.department_id, 0), "
          + "COALESCE(d.code, '(CHUA_PHAN)'), COALESCE(d.name, '(Chưa phân phòng ban)'), "
          + "ps.department_id, ?, ?, ?, ?, ?, ?,\n"
          + PAY_METRICS
          + """
          FROM pay.payslip ps
          JOIN pay.payroll_period pp ON pp.id = ps.payroll_period_id
          LEFT JOIN org.department d ON d.id = ps.department_id
          WHERE pp.company_id = ? AND pp.from_date >= ? AND pp.to_date <= ?
          GROUP BY pp.company_id, ps.department_id, d.code, d.name
          """;

  private static final String SQL_PAY_COMPANY =
      PAY_COLUMNS
          + "SELECT pp.company_id, 'COMPANY', 0, c.code, c.name, NULL, ?, ?, ?, ?, ?, ?,\n"
          + PAY_METRICS
          + """
          FROM pay.payslip ps
          JOIN pay.payroll_period pp ON pp.id = ps.payroll_period_id
          JOIN org.company c ON c.id = pp.company_id
          WHERE pp.company_id = ? AND pp.from_date >= ? AND pp.to_date <= ?
          GROUP BY pp.company_id, c.code, c.name
          """;

  private static final String SQL_PAY_DELETE =
      "DELETE FROM pay.report_payroll WHERE company_id = ? AND period_type = ? AND period_key = ?";

  private final JdbcTemplate jdbcTemplate;
  private final AppProperties properties;

  public ReportServiceImpl(JdbcTemplate jdbcTemplate, AppProperties properties) {
    this.jdbcTemplate = jdbcTemplate;
    this.properties = properties;
  }

  // ------------------------------------------------------------------
  // API công khai
  // ------------------------------------------------------------------

  @Override
  @Transactional
  public ReportResult buildAttendanceMonthly(int year, int month) {
    return buildAttendance(ReportPeriodType.MONTH, year, month);
  }

  @Override
  @Transactional
  public ReportResult buildAttendanceYearly(int year) {
    return buildAttendance(ReportPeriodType.YEAR, year, null);
  }

  @Override
  @Transactional
  public ReportResult buildPayrollMonthly(int year, int month) {
    return buildPayroll(ReportPeriodType.MONTH, year, month);
  }

  @Override
  @Transactional
  public ReportResult buildPayrollYearly(int year) {
    return buildPayroll(ReportPeriodType.YEAR, year, null);
  }

  // ------------------------------------------------------------------
  // Thực thi
  // ------------------------------------------------------------------

  private ReportResult buildAttendance(ReportPeriodType periodType, int year, Integer month) {
    long startNanos = System.nanoTime();
    Long companyId = properties.getDefaultCompanyId();
    String periodKey = periodType.keyOf(year, month);
    LocalDate from = periodType.fromDate(year, month);
    LocalDate to = periodType.toDate(year, month);
    int calendarDays = (int) (to.toEpochDay() - from.toEpochDay() + 1);

    jdbcTemplate.update(SQL_ATT_DELETE, companyId, periodType.name(), periodKey);

    Object[] header = attendanceHeader(periodType, periodKey, year, month, from, to, calendarDays);
    int employeeRows = execute(SQL_ATT_EMPLOYEE, header, companyId, from, to);
    int departmentRows = execute(SQL_ATT_DEPARTMENT, header, companyId, from, to);
    int companyRows = execute(SQL_ATT_COMPANY, header, companyId, from, to);

    log.info(
        "Báo cáo chuyên cần {} {}: {} nhân viên, {} phòng ban, {} công ty, {} ms",
        periodType, periodKey, employeeRows, departmentRows, companyRows,
        (System.nanoTime() - startNanos) / 1_000_000);
    return new ReportResult(periodKey, employeeRows, departmentRows, companyRows);
  }

  private ReportResult buildPayroll(ReportPeriodType periodType, int year, Integer month) {
    long startNanos = System.nanoTime();
    Long companyId = properties.getDefaultCompanyId();
    String periodKey = periodType.keyOf(year, month);
    LocalDate from = periodType.fromDate(year, month);
    LocalDate to = periodType.toDate(year, month);

    jdbcTemplate.update(SQL_PAY_DELETE, companyId, periodType.name(), periodKey);

    Object[] header = payrollHeader(periodType, periodKey, year, month, from, to);
    int employeeRows = execute(SQL_PAY_EMPLOYEE, header, companyId, from, to);
    int departmentRows = execute(SQL_PAY_DEPARTMENT, header, companyId, from, to);
    int companyRows = execute(SQL_PAY_COMPANY, header, companyId, from, to);

    log.info(
        "Báo cáo lương {} {}: {} nhân viên, {} phòng ban, {} công ty, {} ms",
        periodType, periodKey, employeeRows, departmentRows, companyRows,
        (System.nanoTime() - startNanos) / 1_000_000);
    return new ReportResult(periodKey, employeeRows, departmentRows, companyRows);
  }

  /** Ghép phần định danh chu kỳ với ba tham số lọc ở cuối câu lệnh. */
  private int execute(String sql, Object[] header, Long companyId, LocalDate from, LocalDate to) {
    Object[] args = new Object[header.length + 3];
    System.arraycopy(header, 0, args, 0, header.length);
    args[header.length] = companyId;
    args[header.length + 1] = java.sql.Date.valueOf(from);
    args[header.length + 2] = java.sql.Date.valueOf(to);
    return jdbcTemplate.update(sql, args);
  }

  private Object[] attendanceHeader(
      ReportPeriodType periodType, String periodKey, int year, Integer month,
      LocalDate from, LocalDate to, int calendarDays) {
    return new Object[] {
      periodType.name(),
      periodKey,
      (short) year,
      month == null ? null : month.shortValue(),
      java.sql.Date.valueOf(from),
      java.sql.Date.valueOf(to),
      calendarDays
    };
  }

  private Object[] payrollHeader(
      ReportPeriodType periodType, String periodKey, int year, Integer month,
      LocalDate from, LocalDate to) {
    return new Object[] {
      periodType.name(),
      periodKey,
      (short) year,
      month == null ? null : month.shortValue(),
      java.sql.Date.valueOf(from),
      java.sql.Date.valueOf(to)
    };
  }
}
