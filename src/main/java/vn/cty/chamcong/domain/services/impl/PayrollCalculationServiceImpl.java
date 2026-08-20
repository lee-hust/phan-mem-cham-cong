package vn.cty.chamcong.domain.services.impl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.cty.chamcong.config.AppProperties;
import vn.cty.chamcong.domain.calc.InsuranceCalculator;
import vn.cty.chamcong.domain.calc.InsurancePolicy;
import vn.cty.chamcong.domain.calc.InsuranceResult;
import vn.cty.chamcong.domain.calc.PitCalculator;
import vn.cty.chamcong.domain.calc.TaxBracket;
import vn.cty.chamcong.domain.calc.TaxSetting;
import vn.cty.chamcong.domain.enums.CeilingBase;
import vn.cty.chamcong.domain.exceptions.ErrorMessageOm;
import vn.cty.chamcong.domain.exceptions.ExceptionOm;
import vn.cty.chamcong.domain.services.PayrollCalculationService;
import vn.cty.chamcong.domain.services.TimesheetPeriodService;

/**
 * Tính lương theo đúng mười bước của CLAUDE.md mục 8.1.
 *
 * <p>Lớp này chỉ gom dữ liệu và điều phối. Ba phép tính có tính pháp lý —
 * chặn trần bảo hiểm, giảm trừ gia cảnh, biểu thuế luỹ tiến — nằm trong
 * {@link InsuranceCalculator} và {@link PitCalculator}, là mã thuần Java đã có bộ kiểm thử
 * riêng. Không sao chép lại công thức ở đây, vì hai bản sao của một công thức pháp lý chắc
 * chắn sẽ lệch nhau sau vài lần sửa.
 *
 * <p>Tiền làm thêm và làm đêm có phần được miễn thuế: chỉ phần TRẢ CAO HƠN đơn giá giờ ngày
 * thường mới được miễn, phần bằng lương thường vẫn chịu thuế. Đây là chỗ dễ tính sai nhất
 * trong toàn bộ bảng lương nên được tách hẳn thành {@link #taxFreeOvertimePremium}.
 */
@Slf4j
@Service
public class PayrollCalculationServiceImpl implements PayrollCalculationService {

  private static final BigDecimal HOURS_PER_DAY = BigDecimal.valueOf(8);
  private static final BigDecimal MINUTES_PER_HOUR = BigDecimal.valueOf(60);
  private static final BigDecimal RATE_OT_WEEKDAY = new BigDecimal("1.5");
  private static final BigDecimal RATE_OT_WEEKLY_REST = new BigDecimal("2.0");
  private static final BigDecimal RATE_OT_HOLIDAY = new BigDecimal("3.0");
  private static final BigDecimal RATE_NIGHT = new BigDecimal("0.3");
  private static final BigDecimal RATE_OT_NIGHT = new BigDecimal("0.2");

  /** Vị trí của gross và net trong mảng tham số phiếu lương — dùng để cộng tổng kỳ. */
  private static final int IDX_GROSS = 20;
  private static final int IDX_NET = 32;

  private static final String SQL_UPSERT_PAYROLL_PERIOD =
      "INSERT INTO pay.payroll_period (company_id, period_code, timesheet_period_id, from_date, "
          + "to_date, standard_work_days, status) VALUES (?, ?, ?, ?, ?, ?, 'CALCULATING') "
          + "ON CONFLICT (company_id, period_code) DO UPDATE SET "
          + "standard_work_days = EXCLUDED.standard_work_days, status = 'CALCULATING'";

  private static final String SQL_FIND_PAYROLL_PERIOD =
      "SELECT id FROM pay.payroll_period WHERE company_id = ? AND period_code = ?";

  /** Một dòng đầu vào tính lương: bảng công đã tổng hợp ghép với hợp đồng và hồ sơ nhân viên. */
  private static final String SQL_LOAD_INPUT =
      """
      SELECT ts.employee_id, ts.department_id,
             ts.actual_work_days, ts.paid_leave_days, ts.unpaid_leave_days,
             ts.ot_weekday_minutes, ts.ot_weekly_rest_minutes, ts.ot_holiday_minutes,
             ts.ot_night_minutes, ts.night_minutes,
             c.id AS contract_id, c.base_salary, c.insurance_salary, c.salary_rate,
             COALESCE(mw.monthly_amount, 0) AS min_wage_region,
             (SELECT COUNT(*) FROM org.dependent d
               WHERE d.employee_id = ts.employee_id AND d.is_active = TRUE
                 AND d.valid_from <= ? AND (d.valid_to IS NULL OR d.valid_to >= ?)) AS dependent_count
      FROM att.timesheet_summary ts
      JOIN org.employee e ON e.id = ts.employee_id
      LEFT JOIN LATERAL (
          SELECT ec.* FROM org.employee_contract ec
          WHERE ec.employee_id = ts.employee_id AND ec.status = 'ACTIVE'
          ORDER BY ec.start_date DESC LIMIT 1) c ON TRUE
      LEFT JOIN org.branch b ON b.id = e.branch_id
      LEFT JOIN LATERAL (
          SELECT m.monthly_amount FROM pay.min_wage_region m
          WHERE m.region = b.min_wage_region AND m.effective_from <= ?
            AND (m.effective_to IS NULL OR m.effective_to >= ?)
          ORDER BY m.effective_from DESC LIMIT 1) mw ON TRUE
      WHERE ts.period_id = ?
      ORDER BY ts.employee_id
      """;

  private static final String SQL_LOAD_ALLOWANCE =
      """
      SELECT esc.employee_id,
             COALESCE(SUM(esc.amount) FILTER (WHERE sc.is_taxable), 0)       AS taxable,
             COALESCE(SUM(esc.amount) FILTER (WHERE NOT sc.is_taxable), 0)   AS non_taxable
      FROM pay.employee_salary_component esc
      JOIN pay.salary_component sc ON sc.id = esc.component_id
      WHERE sc.is_active = TRUE AND sc.component_type <> 'DEDUCTION'
        AND esc.effective_from <= ? AND (esc.effective_to IS NULL OR esc.effective_to >= ?)
      GROUP BY esc.employee_id
      """;

  private static final String SQL_UPSERT_PAYSLIP =
      """
      INSERT INTO pay.payslip (
          payroll_period_id, employee_id, contract_id, department_id,
          standard_work_days, actual_work_days, paid_leave_days, unpaid_leave_days,
          ot_weekday_minutes, ot_weekly_rest_minutes, ot_holiday_minutes, ot_night_minutes,
          base_salary, insurance_salary, hourly_rate, salary_by_workday, ot_amount,
          allowance_taxable, allowance_non_taxable, bonus_amount, gross_income,
          insurance_employee_total, insurance_employer_total, union_fee,
          taxable_income, personal_deduction, dependent_count, dependent_deduction,
          assessable_income, pit_amount, other_deduction, advance_amount, net_income,
          status, calculated_at)
      VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?,
              ?, ?, ?, ?, ?, 'CALCULATED', now())
      ON CONFLICT (payroll_period_id, employee_id) DO UPDATE SET
          contract_id = EXCLUDED.contract_id,
          department_id = EXCLUDED.department_id,
          standard_work_days = EXCLUDED.standard_work_days,
          actual_work_days = EXCLUDED.actual_work_days,
          paid_leave_days = EXCLUDED.paid_leave_days,
          unpaid_leave_days = EXCLUDED.unpaid_leave_days,
          ot_weekday_minutes = EXCLUDED.ot_weekday_minutes,
          ot_weekly_rest_minutes = EXCLUDED.ot_weekly_rest_minutes,
          ot_holiday_minutes = EXCLUDED.ot_holiday_minutes,
          ot_night_minutes = EXCLUDED.ot_night_minutes,
          base_salary = EXCLUDED.base_salary,
          insurance_salary = EXCLUDED.insurance_salary,
          hourly_rate = EXCLUDED.hourly_rate,
          salary_by_workday = EXCLUDED.salary_by_workday,
          ot_amount = EXCLUDED.ot_amount,
          allowance_taxable = EXCLUDED.allowance_taxable,
          allowance_non_taxable = EXCLUDED.allowance_non_taxable,
          bonus_amount = EXCLUDED.bonus_amount,
          gross_income = EXCLUDED.gross_income,
          insurance_employee_total = EXCLUDED.insurance_employee_total,
          insurance_employer_total = EXCLUDED.insurance_employer_total,
          union_fee = EXCLUDED.union_fee,
          taxable_income = EXCLUDED.taxable_income,
          personal_deduction = EXCLUDED.personal_deduction,
          dependent_count = EXCLUDED.dependent_count,
          dependent_deduction = EXCLUDED.dependent_deduction,
          assessable_income = EXCLUDED.assessable_income,
          pit_amount = EXCLUDED.pit_amount,
          other_deduction = EXCLUDED.other_deduction,
          advance_amount = EXCLUDED.advance_amount,
          net_income = EXCLUDED.net_income,
          status = 'CALCULATED',
          calculated_at = now()
      """;

  private static final String SQL_CLOSE_PERIOD =
      "UPDATE pay.payroll_period SET status = 'CALCULATED', calculated_at = now(), "
          + "total_gross = ?, total_net = ?, employee_count = ? WHERE id = ?";

  private final JdbcTemplate jdbcTemplate;
  private final AppProperties properties;
  private final TimesheetPeriodService timesheetPeriodService;
  private final InsuranceCalculator insuranceCalculator = new InsuranceCalculator();
  private final PitCalculator pitCalculator = new PitCalculator();

  public PayrollCalculationServiceImpl(
      JdbcTemplate jdbcTemplate,
      AppProperties properties,
      TimesheetPeriodService timesheetPeriodService) {
    this.jdbcTemplate = jdbcTemplate;
    this.properties = properties;
    this.timesheetPeriodService = timesheetPeriodService;
  }

  private record PayrollInput(
      long employeeId, Long departmentId, Long contractId,
      BigDecimal actualWorkDays, BigDecimal paidLeaveDays, BigDecimal unpaidLeaveDays,
      int otWeekdayMinutes, int otWeeklyRestMinutes, int otHolidayMinutes,
      int otNightMinutes, int nightMinutes,
      BigDecimal baseSalary, BigDecimal insuranceSalary, BigDecimal salaryRate,
      BigDecimal minWageRegion, int dependentCount) {}

  private record Allowance(BigDecimal taxable, BigDecimal nonTaxable) {

    static Allowance zero() {
      return new Allowance(BigDecimal.ZERO, BigDecimal.ZERO);
    }

    BigDecimal total() {
      return taxable.add(nonTaxable);
    }
  }

  @Override
  @Transactional
  public PayrollResult calculatePeriod(int year, int month, BigDecimal standardWorkDays) {
    long startNanos = System.nanoTime();
    Long companyId = properties.getDefaultCompanyId();
    LocalDate from = TimesheetPeriodService.firstDay(year, month);
    LocalDate to = TimesheetPeriodService.lastDay(year, month);
    String periodCode = TimesheetPeriodService.periodCode(year, month);

    Long timesheetPeriodId = timesheetPeriodService.openPeriod(year, month);
    BigDecimal workDays =
        standardWorkDays != null ? standardWorkDays : defaultStandardWorkDays(from, to);
    if (workDays.signum() <= 0) {
      throw new ExceptionOm(
          ErrorMessageOm.VALIDATION_FAILED, "Số ngày công chuẩn phải lớn hơn 0");
    }

    Long payrollPeriodId = upsertPayrollPeriod(companyId, periodCode, timesheetPeriodId, from, to, workDays);

    List<PayrollInput> inputs = loadInputs(timesheetPeriodId, to);
    if (inputs.isEmpty()) {
      throw new ExceptionOm(
          ErrorMessageOm.PERIOD_NOT_LOCKED,
          "Kỳ công %s chưa được tổng hợp — chạy tổng hợp bảng công trước khi tính lương."
              .formatted(periodCode));
    }

    Map<Long, Allowance> allowances = loadAllowances(to);
    TaxSetting taxSetting = loadTaxSetting(to);
    List<TaxBracket> brackets = loadTaxBrackets(to);
    List<InsurancePolicy> policies = loadInsurancePolicies(to);
    BigDecimal referenceSalary = readDecimalConfig("payroll.reference_salary", new BigDecimal("2340000"));
    BigDecimal unionFeeRate = readDecimalConfig("payroll.union_fee_rate", new BigDecimal("0.01"));

    List<Object[]> rows = new ArrayList<>(inputs.size());
    BigDecimal totalGross = BigDecimal.ZERO;
    BigDecimal totalNet = BigDecimal.ZERO;
    int skipped = 0;

    for (PayrollInput input : inputs) {
      if (input.baseSalary() == null || input.baseSalary().signum() <= 0) {
        skipped++;
        continue;
      }
      Object[] row =
          buildPayslip(payrollPeriodId, input, workDays,
              allowances.getOrDefault(input.employeeId(), Allowance.zero()),
              taxSetting, brackets, policies, referenceSalary, unionFeeRate);
      rows.add(row);
      totalGross = totalGross.add((BigDecimal) row[IDX_GROSS]);
      totalNet = totalNet.add((BigDecimal) row[IDX_NET]);
    }

    jdbcTemplate.batchUpdate(SQL_UPSERT_PAYSLIP, rows);
    jdbcTemplate.update(SQL_CLOSE_PERIOD, totalGross, totalNet, rows.size(), payrollPeriodId);

    log.info(
        "Tính lương kỳ {}: {} phiếu, {} bỏ qua (không có hợp đồng), tổng gross {}, tổng net {}, {} ms",
        periodCode, rows.size(), skipped, totalGross, totalNet,
        (System.nanoTime() - startNanos) / 1_000_000);

    return new PayrollResult(payrollPeriodId, periodCode, rows.size(), skipped, totalGross, totalNet);
  }

  // ------------------------------------------------------------------
  // Mười bước tính lương
  // ------------------------------------------------------------------

  private Object[] buildPayslip(
      Long payrollPeriodId, PayrollInput in, BigDecimal standardWorkDays, Allowance allowance,
      TaxSetting taxSetting, List<TaxBracket> brackets, List<InsurancePolicy> policies,
      BigDecimal referenceSalary, BigDecimal unionFeeRate) {

    BigDecimal salaryRate = in.salaryRate() == null ? BigDecimal.ONE : in.salaryRate();

    // ① Lương theo ngày công
    BigDecimal paidDays = nz(in.actualWorkDays()).add(nz(in.paidLeaveDays()));
    BigDecimal salaryByWorkday =
        money(in.baseSalary().multiply(salaryRate)
            .divide(standardWorkDays, 6, RoundingMode.HALF_UP)
            .multiply(paidDays));

    // ② Đơn giá giờ
    BigDecimal hourlyRate =
        in.baseSalary()
            .divide(standardWorkDays, 6, RoundingMode.HALF_UP)
            .divide(HOURS_PER_DAY, 4, RoundingMode.HALF_UP);

    // ③ Tiền làm thêm và làm đêm
    BigDecimal otAmount = money(hourlyRate.multiply(overtimeCoefficient(in)));

    // ④ và ⑤ GROSS
    BigDecimal bonus = BigDecimal.ZERO;
    BigDecimal gross = money(salaryByWorkday.add(otAmount).add(allowance.total()).add(bonus));

    // ⑥ Bảo hiểm — căn cứ là lương hợp đồng, không phải thu nhập thực nhận
    BigDecimal insuranceSalary =
        in.insuranceSalary() == null || in.insuranceSalary().signum() <= 0
            ? in.baseSalary()
            : in.insuranceSalary();
    InsuranceResult insurance =
        insuranceCalculator.calculate(insuranceSalary, referenceSalary, in.minWageRegion(), policies);
    BigDecimal unionFee = money(insuranceSalary.multiply(unionFeeRate));

    // ⑦ Thu nhập chịu thuế
    BigDecimal taxableIncome =
        gross.subtract(allowance.nonTaxable()).subtract(taxFreeOvertimePremium(in, hourlyRate));
    taxableIncome = taxableIncome.signum() > 0 ? money(taxableIncome) : BigDecimal.ZERO;

    // ⑧ Thu nhập tính thuế
    BigDecimal assessableIncome =
        pitCalculator.assessableIncome(
            taxableIncome, insurance.employeeTotal(), in.dependentCount(), taxSetting);

    // ⑨ Thuế TNCN
    BigDecimal pit = pitCalculator.taxQuick(assessableIncome, brackets);

    // ⑩ NET
    BigDecimal otherDeduction = BigDecimal.ZERO;
    BigDecimal advance = BigDecimal.ZERO;
    BigDecimal net =
        money(gross
            .subtract(insurance.employeeTotal())
            .subtract(pit)
            .subtract(unionFee)
            .subtract(advance)
            .subtract(otherDeduction));

    return new Object[] {
      payrollPeriodId, in.employeeId(), in.contractId(), in.departmentId(),
      standardWorkDays, nz(in.actualWorkDays()), nz(in.paidLeaveDays()), nz(in.unpaidLeaveDays()),
      in.otWeekdayMinutes(), in.otWeeklyRestMinutes(), in.otHolidayMinutes(), in.otNightMinutes(),
      in.baseSalary(), insuranceSalary, hourlyRate, salaryByWorkday, otAmount,
      allowance.taxable(), allowance.nonTaxable(), bonus, gross,
      insurance.employeeTotal(), insurance.employerTotal(), unionFee,
      taxableIncome, taxSetting.personalDeduction(), (short) in.dependentCount(),
      taxSetting.dependentDeduction().multiply(BigDecimal.valueOf(in.dependentCount())),
      assessableIncome, pit, otherDeduction, advance, net
    };
  }

  /** Hệ số quy đổi tổng giờ làm thêm và làm đêm ra bội số đơn giá giờ — bước ③. */
  private BigDecimal overtimeCoefficient(PayrollInput in) {
    return hours(in.otWeekdayMinutes()).multiply(RATE_OT_WEEKDAY)
        .add(hours(in.otWeeklyRestMinutes()).multiply(RATE_OT_WEEKLY_REST))
        .add(hours(in.otHolidayMinutes()).multiply(RATE_OT_HOLIDAY))
        .add(hours(in.nightMinutes()).multiply(RATE_NIGHT))
        .add(hours(in.otNightMinutes()).multiply(RATE_OT_NIGHT));
  }

  /**
   * Phần tiền làm thêm được miễn thuế — bước ⑦.
   *
   * <p>Luật chỉ miễn phần TRẢ CAO HƠN đơn giá giờ ngày thường. Làm thêm ngày thường hưởng 150%
   * thì 100% vẫn chịu thuế, chỉ 50% chênh lệch được miễn. Tính nhầm thành miễn toàn bộ tiền
   * làm thêm sẽ khai thiếu thuế cho mọi nhân viên có tăng ca.
   */
  private BigDecimal taxFreeOvertimePremium(PayrollInput in, BigDecimal hourlyRate) {
    BigDecimal premiumCoefficient =
        hours(in.otWeekdayMinutes()).multiply(RATE_OT_WEEKDAY.subtract(BigDecimal.ONE))
            .add(hours(in.otWeeklyRestMinutes()).multiply(RATE_OT_WEEKLY_REST.subtract(BigDecimal.ONE)))
            .add(hours(in.otHolidayMinutes()).multiply(RATE_OT_HOLIDAY.subtract(BigDecimal.ONE)))
            .add(hours(in.nightMinutes()).multiply(RATE_NIGHT))
            .add(hours(in.otNightMinutes()).multiply(RATE_OT_NIGHT));
    return money(hourlyRate.multiply(premiumCoefficient));
  }

  // ------------------------------------------------------------------
  // Nạp dữ liệu
  // ------------------------------------------------------------------

  private Long upsertPayrollPeriod(
      Long companyId, String periodCode, Long timesheetPeriodId,
      LocalDate from, LocalDate to, BigDecimal workDays) {
    jdbcTemplate.update(
        SQL_UPSERT_PAYROLL_PERIOD,
        companyId, periodCode, timesheetPeriodId,
        java.sql.Date.valueOf(from), java.sql.Date.valueOf(to), workDays);
    return jdbcTemplate.queryForObject(SQL_FIND_PAYROLL_PERIOD, Long.class, companyId, periodCode);
  }

  private List<PayrollInput> loadInputs(Long timesheetPeriodId, LocalDate asOf) {
    java.sql.Date date = java.sql.Date.valueOf(asOf);
    return jdbcTemplate.query(
        SQL_LOAD_INPUT,
        (rs, rowNum) ->
            new PayrollInput(
                rs.getLong("employee_id"),
                (Long) rs.getObject("department_id"),
                (Long) rs.getObject("contract_id"),
                rs.getBigDecimal("actual_work_days"),
                rs.getBigDecimal("paid_leave_days"),
                rs.getBigDecimal("unpaid_leave_days"),
                rs.getInt("ot_weekday_minutes"),
                rs.getInt("ot_weekly_rest_minutes"),
                rs.getInt("ot_holiday_minutes"),
                rs.getInt("ot_night_minutes"),
                rs.getInt("night_minutes"),
                rs.getBigDecimal("base_salary"),
                rs.getBigDecimal("insurance_salary"),
                rs.getBigDecimal("salary_rate"),
                rs.getBigDecimal("min_wage_region"),
                rs.getInt("dependent_count")),
        date, date, date, date, timesheetPeriodId);
  }

  private Map<Long, Allowance> loadAllowances(LocalDate asOf) {
    Map<Long, Allowance> allowances = new HashMap<>();
    java.sql.Date date = java.sql.Date.valueOf(asOf);
    // Lambda phải ở dạng KHỐI, không được viết gọn thành một biểu thức.
    // Viết gọn thì `allowances.put(...)` vừa trả về giá trị vừa dùng được như câu lệnh,
    // nên khớp cả RowCallbackHandler lẫn ResultSetExtractor<T> và trình biên dịch báo
    // "reference to query is ambiguous". Cặp ngoặc nhọn khiến lambda chỉ còn hợp lệ với
    // RowCallbackHandler.
    jdbcTemplate.query(
        SQL_LOAD_ALLOWANCE,
        (RowCallbackHandler)
            rs -> {
              allowances.put(
                  rs.getLong("employee_id"),
                  new Allowance(rs.getBigDecimal("taxable"), rs.getBigDecimal("non_taxable")));
            },
        date, date);
    return allowances;
  }

  private TaxSetting loadTaxSetting(LocalDate asOf) {
    java.sql.Date date = java.sql.Date.valueOf(asOf);
    List<TaxSetting> settings =
        jdbcTemplate.query(
            "SELECT personal_deduction, dependent_deduction FROM pay.tax_setting "
                + "WHERE effective_from <= ? AND (effective_to IS NULL OR effective_to >= ?) "
                + "ORDER BY effective_from DESC LIMIT 1",
            (rs, rowNum) ->
                new TaxSetting(
                    rs.getBigDecimal("personal_deduction"), rs.getBigDecimal("dependent_deduction")),
            date, date);
    if (settings.isEmpty()) {
      throw new ExceptionOm(
          ErrorMessageOm.TAX_CONFIG_MISSING, "Chưa có cấu hình giảm trừ gia cảnh hiệu lực " + asOf);
    }
    return settings.get(0);
  }

  private List<TaxBracket> loadTaxBrackets(LocalDate asOf) {
    java.sql.Date date = java.sql.Date.valueOf(asOf);
    List<TaxBracket> brackets =
        jdbcTemplate.query(
            "SELECT bracket_order, from_amount, to_amount, rate, quick_deduction "
                + "FROM pay.tax_bracket WHERE effective_from <= ? "
                + "AND (effective_to IS NULL OR effective_to >= ?) ORDER BY bracket_order",
            (rs, rowNum) ->
                new TaxBracket(
                    rs.getInt("bracket_order"),
                    rs.getBigDecimal("from_amount"),
                    rs.getBigDecimal("to_amount"),
                    rs.getBigDecimal("rate"),
                    rs.getBigDecimal("quick_deduction")),
            date, date);
    if (brackets.isEmpty()) {
      throw new ExceptionOm(
          ErrorMessageOm.TAX_CONFIG_MISSING, "Chưa có biểu thuế TNCN hiệu lực " + asOf);
    }
    return brackets;
  }

  private List<InsurancePolicy> loadInsurancePolicies(LocalDate asOf) {
    java.sql.Date date = java.sql.Date.valueOf(asOf);
    return jdbcTemplate.query(
        "SELECT code, employee_rate, employer_rate, ceiling_base, ceiling_multiplier "
            + "FROM pay.insurance_policy WHERE effective_from <= ? "
            + "AND (effective_to IS NULL OR effective_to >= ?) ORDER BY code",
        (rs, rowNum) ->
            new InsurancePolicy(
                rs.getString("code"),
                rs.getBigDecimal("employee_rate"),
                rs.getBigDecimal("employer_rate"),
                CeilingBase.valueOf(rs.getString("ceiling_base")),
                rs.getBigDecimal("ceiling_multiplier")),
        date, date);
  }

  private BigDecimal readDecimalConfig(String key, BigDecimal fallback) {
    List<String> values =
        jdbcTemplate.queryForList(
            "SELECT config_value FROM sys.config WHERE config_key = ?", String.class, key);
    if (values.isEmpty()) {
      return fallback;
    }
    try {
      return new BigDecimal(values.get(0).trim());
    } catch (NumberFormatException e) {
      log.warn("Cấu hình {} = '{}' không phải số, dùng mặc định {}", key, values.get(0), fallback);
      return fallback;
    }
  }

  /** Số ngày làm việc thực tế của tháng: trừ thứ Bảy và Chủ nhật. */
  private BigDecimal defaultStandardWorkDays(LocalDate from, LocalDate to) {
    int count = 0;
    for (LocalDate date = from; !date.isAfter(to); date = date.plusDays(1)) {
      int dow = date.getDayOfWeek().getValue();
      if (dow <= 5) {
        count++;
      }
    }
    return BigDecimal.valueOf(count);
  }

  // ------------------------------------------------------------------
  // Tiện ích số học
  // ------------------------------------------------------------------

  private BigDecimal hours(int minutes) {
    return BigDecimal.valueOf(minutes).divide(MINUTES_PER_HOUR, 6, RoundingMode.HALF_UP);
  }

  /** Làm tròn tiền về đồng — CLAUDE.md mục 8.3. */
  private BigDecimal money(BigDecimal amount) {
    return amount.setScale(0, RoundingMode.HALF_UP);
  }

  private BigDecimal nz(BigDecimal value) {
    return value == null ? BigDecimal.ZERO : value;
  }
}
