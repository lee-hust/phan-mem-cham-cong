package vn.cty.chamcong.domain.services.impl;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import vn.cty.chamcong.config.AppProperties;
import vn.cty.chamcong.domain.calc.CalcConfig;
import vn.cty.chamcong.domain.calc.DailyCalcInput;
import vn.cty.chamcong.domain.calc.DailyCalcResult;
import vn.cty.chamcong.domain.calc.DailyCalculator;
import vn.cty.chamcong.domain.calc.LeaveSpan;
import vn.cty.chamcong.domain.calc.OvertimeApproval;
import vn.cty.chamcong.domain.calc.PunchRecord;
import vn.cty.chamcong.domain.calc.RosterDay;
import vn.cty.chamcong.domain.calc.ShiftSpec;
import vn.cty.chamcong.domain.entities.Shift;
import vn.cty.chamcong.domain.enums.DayType;
import vn.cty.chamcong.domain.enums.LeaveSession;
import vn.cty.chamcong.domain.repositories.ShiftRepository;
import vn.cty.chamcong.domain.services.BulkAttendanceCalculationService;
import vn.cty.chamcong.domain.services.CalcConfigService;

/**
 * Tính công hàng loạt: nạp cả ngày bằng bảy câu truy vấn, chạy engine trong bộ nhớ, ghi theo lô.
 *
 * <p>Ranh giới trách nhiệm giữ nguyên như thiết kế gốc: lớp này chỉ <b>gom dữ liệu</b>,
 * <b>gọi engine</b> và <b>ghi kết quả</b>. Không có một dòng luật nghiệp vụ nào ở đây; toàn bộ
 * nằm trong {@link DailyCalculator}.
 *
 * <p>Ngày đã khoá không bị ghi đè — điều kiện {@code AND ad.is_locked = FALSE} nằm ngay trong
 * mệnh đề {@code ON CONFLICT DO UPDATE}, nên kể cả khi có hai job chạy chồng nhau thì dữ liệu
 * kỳ đã chốt vẫn an toàn. CLAUDE.md mục 12 cấm sửa bảng công đã khoá.
 */
@Slf4j
@Service
public class BulkAttendanceCalculationServiceImpl implements BulkAttendanceCalculationService {

  private static final String SQL_EMPLOYEES =
      "SELECT id, company_id, department_id FROM org.employee "
          + "WHERE is_active = TRUE AND exempt_from_timekeeping = FALSE "
          + "AND hire_date <= ? AND (resign_date IS NULL OR resign_date >= ?) "
          + "ORDER BY id";

  private static final String SQL_ROSTER =
      "SELECT employee_id, shift_id, is_day_off, is_weekly_rest FROM att.roster WHERE work_date = ?";

  /**
   * Chọn punch theo cột {@code work_date} — <b>khác</b> {@code DailyCalculationService}, lớp đó
   * chọn theo cửa sổ thời gian quanh ca.
   *
   * <p>Hai cách cho cùng kết quả khi {@code work_date} được gán đúng lúc thu thập dữ liệu, mà
   * đó chính là mục đích của cột này ("Ngày làm việc quy chiếu — do service gán", xem V2). Với
   * ca đêm, punch lúc 01:00 ngày 02 phải mang {@code work_date} = ngày 01.
   *
   * <p>Nếu về sau có nguồn dữ liệu ghi sai {@code work_date} thì hai đường sẽ lệch nhau. Khi ấy
   * phải sửa ở khâu thu thập chứ không phải ở đây — quét theo thời gian cho toàn bộ 2.000 nhân
   * viên sẽ đánh mất chính lợi thế tốc độ của lớp này.
   */
  private static final String SQL_PUNCHES =
      "SELECT id, employee_id, punch_time, source FROM att.raw_punch "
          + "WHERE work_date = ? AND is_valid = TRUE ORDER BY employee_id, punch_time";

  private static final String SQL_LEAVES =
      "SELECT r.employee_id, d.request_id, r.leave_type_id, d.session, d.day_fraction, "
          + "d.leave_minutes, t.is_paid, t.count_as_work_day "
          + "FROM att.leave_request_day d "
          + "JOIN att.leave_request r ON r.id = d.request_id "
          + "JOIN att.leave_type t ON t.id = r.leave_type_id "
          + "WHERE d.leave_date = ? AND r.status = 'APPROVED'";

  private static final String SQL_OVERTIMES =
      "SELECT employee_id, id, COALESCE(approved_minutes, planned_minutes) AS minutes "
          + "FROM att.overtime_request WHERE work_date = ? AND status = 'APPROVED'";

  private static final String SQL_HOLIDAY =
      "SELECT COUNT(*) FROM att.holiday WHERE company_id = ? AND holiday_date = ?";

  private static final String SQL_LOCKED =
      "SELECT employee_id FROM att.attendance_daily WHERE work_date = ? AND is_locked = TRUE";

  private static final String SQL_UPSERT_DAILY =
      """
      INSERT INTO att.attendance_daily (
          company_id, employee_id, work_date, department_id, shift_id, day_type,
          expected_in, expected_out, first_check_in, last_check_out, punch_count,
          work_minutes, paid_minutes, break_minutes, late_minutes, early_leave_minutes,
          absent_minutes, leave_minutes, night_minutes,
          ot_weekday_minutes, ot_weekly_rest_minutes, ot_holiday_minutes,
          ot_night_minutes, ot_total_minutes,
          work_day_value, leave_day_value, leave_type_id,
          status, has_violation, applied_adjustment_id, applied_overtime_id, applied_leave_id,
          is_locked, calc_version, calculated_at, note, updated_at)
      VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?,
              ?, ?, ?, ?, ?, FALSE, 1, now(), ?, now())
      ON CONFLICT (employee_id, work_date) DO UPDATE SET
          department_id = EXCLUDED.department_id,
          shift_id = EXCLUDED.shift_id,
          day_type = EXCLUDED.day_type,
          expected_in = EXCLUDED.expected_in,
          expected_out = EXCLUDED.expected_out,
          first_check_in = EXCLUDED.first_check_in,
          last_check_out = EXCLUDED.last_check_out,
          punch_count = EXCLUDED.punch_count,
          work_minutes = EXCLUDED.work_minutes,
          paid_minutes = EXCLUDED.paid_minutes,
          break_minutes = EXCLUDED.break_minutes,
          late_minutes = EXCLUDED.late_minutes,
          early_leave_minutes = EXCLUDED.early_leave_minutes,
          absent_minutes = EXCLUDED.absent_minutes,
          leave_minutes = EXCLUDED.leave_minutes,
          night_minutes = EXCLUDED.night_minutes,
          ot_weekday_minutes = EXCLUDED.ot_weekday_minutes,
          ot_weekly_rest_minutes = EXCLUDED.ot_weekly_rest_minutes,
          ot_holiday_minutes = EXCLUDED.ot_holiday_minutes,
          ot_night_minutes = EXCLUDED.ot_night_minutes,
          ot_total_minutes = EXCLUDED.ot_total_minutes,
          work_day_value = EXCLUDED.work_day_value,
          leave_day_value = EXCLUDED.leave_day_value,
          leave_type_id = EXCLUDED.leave_type_id,
          status = EXCLUDED.status,
          has_violation = EXCLUDED.has_violation,
          applied_adjustment_id = EXCLUDED.applied_adjustment_id,
          applied_overtime_id = EXCLUDED.applied_overtime_id,
          applied_leave_id = EXCLUDED.applied_leave_id,
          calc_version = att.attendance_daily.calc_version + 1,
          calculated_at = now(),
          note = EXCLUDED.note,
          updated_at = now()
      WHERE att.attendance_daily.is_locked = FALSE
      """;

  private final JdbcTemplate jdbcTemplate;
  private final ShiftRepository shiftRepository;
  private final CalcConfigService calcConfigService;
  private final AppProperties properties;
  private final TransactionTemplate perDayTransaction;
  private final DailyCalculator calculator = new DailyCalculator();

  public BulkAttendanceCalculationServiceImpl(
      JdbcTemplate jdbcTemplate,
      ShiftRepository shiftRepository,
      CalcConfigService calcConfigService,
      AppProperties properties,
      PlatformTransactionManager transactionManager) {
    this.jdbcTemplate = jdbcTemplate;
    this.shiftRepository = shiftRepository;
    this.calcConfigService = calcConfigService;
    this.properties = properties;
    this.perDayTransaction = new TransactionTemplate(transactionManager);
    this.perDayTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
  }

  private record EmployeeRow(long id, long companyId, Long departmentId) {}

  private record RosterRow(Long shiftId, boolean dayOff, boolean weeklyRest) {}

  /**
   * Mỗi ngày chạy trong một transaction RIÊNG, mở bằng {@link TransactionTemplate}.
   *
   * <p>Không dùng {@code @Transactional} trên phương thức này được: {@link #calculateRange} gọi
   * thẳng {@code calculateDay(date)} qua {@code this}, tức là self-invocation — lời gọi đi vào
   * đối tượng thật chứ không qua proxy Spring, nên annotation mất tác dụng hoàn toàn và cả
   * khoảng ngày sẽ chạy ngoài transaction. Đây đúng là cái bẫy mà
   * {@code TimesheetRecalculationService} trong dự án này đã ghi chú cảnh báo.
   *
   * <p>Tách transaction theo từng ngày chứ không bọc cả khoảng: một năm là 365 lô ghi, gộp vào
   * một transaction sẽ giữ khoá quá lâu và phình WAL. Một ngày lỗi cũng không kéo đổ cả năm.
   */
  @Override
  public BulkResult calculateDay(LocalDate workDate) {
    return perDayTransaction.execute(status -> calculateDayInTransaction(workDate));
  }

  private BulkResult calculateDayInTransaction(LocalDate workDate) {
    long startNanos = System.nanoTime();
    ZoneId zone = properties.zoneId();
    CalcConfig config = calcConfigService.get();

    List<EmployeeRow> employees = loadEmployees(workDate);
    if (employees.isEmpty()) {
      log.warn("Ngày {} không có nhân viên nào đang làm việc", workDate);
      return BulkResult.empty();
    }

    Map<Long, ShiftSpec> shiftSpecs = loadShiftSpecs();
    Map<Long, RosterRow> rosters = loadRosters(workDate);
    Map<Long, List<PunchRecord>> punches = loadPunches(workDate);
    Map<Long, List<LeaveSpan>> leaves = loadLeaves(workDate);
    Map<Long, List<OvertimeApproval>> overtimes = loadOvertimes(workDate);
    Set<Long> lockedEmployees = loadLockedEmployees(workDate);
    boolean holiday = isHoliday(workDate);

    List<Object[]> rows = new ArrayList<>(employees.size());
    int calculated = 0;
    int lockedSkipped = 0;
    int failed = 0;

    for (EmployeeRow employee : employees) {
      if (lockedEmployees.contains(employee.id())) {
        lockedSkipped++;
        continue;
      }
      try {
        DailyCalcInput input =
            buildInput(employee, workDate, zone, config, shiftSpecs, rosters, punches, leaves,
                overtimes, holiday);
        DailyCalcResult result = calculator.calculate(input);
        rows.add(toRow(employee, result));
        calculated++;
      } catch (RuntimeException e) {
        failed++;
        log.error("Lỗi tính công nhân viên {} ngày {}", employee.id(), workDate, e);
      }
    }

    if (!rows.isEmpty()) {
      jdbcTemplate.batchUpdate(SQL_UPSERT_DAILY, rows);
    }

    log.info(
        "Tính công ngày {}: {} bản ghi, {} đã khoá bỏ qua, {} lỗi, {} ms",
        workDate, calculated, lockedSkipped, failed,
        (System.nanoTime() - startNanos) / 1_000_000);
    return new BulkResult(calculated, lockedSkipped, failed, 1);
  }

  @Override
  public BulkResult calculateRange(LocalDate fromDate, LocalDate toDate) {
    if (fromDate.isAfter(toDate)) {
      throw new IllegalArgumentException("Ngày bắt đầu phải nhỏ hơn hoặc bằng ngày kết thúc");
    }
    BulkResult total = BulkResult.empty();
    for (LocalDate date = fromDate; !date.isAfter(toDate); date = date.plusDays(1)) {
      total = total.plus(calculateDay(date));
    }
    log.info(
        "Tính công {} → {}: {} bản ghi trong {} ngày, {} lỗi",
        fromDate, toDate, total.calculated(), total.daysProcessed(), total.failed());
    return total;
  }

  // ------------------------------------------------------------------
  // Gom dữ liệu đầu vào
  // ------------------------------------------------------------------

  private DailyCalcInput buildInput(
      EmployeeRow employee, LocalDate workDate, ZoneId zone, CalcConfig config,
      Map<Long, ShiftSpec> shiftSpecs, Map<Long, RosterRow> rosters,
      Map<Long, List<PunchRecord>> punches, Map<Long, List<LeaveSpan>> leaves,
      Map<Long, List<OvertimeApproval>> overtimes, boolean holiday) {

    RosterRow roster = rosters.get(employee.id());
    ShiftSpec shift = roster == null || roster.shiftId() == null ? null : shiftSpecs.get(roster.shiftId());

    RosterDay rosterDay;
    if (holiday) {
      rosterDay = new RosterDay(DayType.HOLIDAY, shift);
    } else if (roster == null) {
      rosterDay = RosterDay.dayOff();
    } else if (roster.dayOff()) {
      rosterDay = new RosterDay(roster.weeklyRest() ? DayType.WEEKLY_REST : DayType.DAY_OFF, null);
    } else if (shift == null) {
      rosterDay = RosterDay.dayOff();
    } else {
      rosterDay = RosterDay.working(shift);
    }

    return DailyCalcInput.builder(employee.id(), workDate)
        .zone(zone)
        .roster(rosterDay)
        .config(config)
        .punches(punches.getOrDefault(employee.id(), List.of()))
        .leaves(leaves.getOrDefault(employee.id(), List.of()))
        .overtimes(overtimes.getOrDefault(employee.id(), List.of()))
        .build();
  }

  private List<EmployeeRow> loadEmployees(LocalDate workDate) {
    java.sql.Date date = java.sql.Date.valueOf(workDate);
    return jdbcTemplate.query(
        SQL_EMPLOYEES,
        (rs, rowNum) ->
            new EmployeeRow(rs.getLong("id"), rs.getLong("company_id"),
                (Long) rs.getObject("department_id")),
        date, date);
  }

  private Map<Long, ShiftSpec> loadShiftSpecs() {
    Map<Long, ShiftSpec> specs = new HashMap<>();
    for (Shift shift : shiftRepository.findByActiveTrue()) {
      specs.put(shift.getId(), shift.toSpec());
    }
    return specs;
  }

  /**
   * Bốn hàm nạp dưới đây đều phải ép kiểu tường minh sang {@link RowCallbackHandler}.
   *
   * <p>{@code JdbcTemplate} có hai nạp chồng cùng nhận một tham số hàm:
   * {@code query(String, RowCallbackHandler, Object...)} và
   * {@code query(String, ResultSetExtractor<T>, Object...)}. Với lambda ẩn kiểu, Java xét tính
   * khả dụng CHỈ theo số tham số chứ không nhìn thân lambda, nên cả hai đều khớp và trình biên
   * dịch báo {@code reference to query is ambiguous}. Ép kiểu là cách duy nhất chỉ rõ ý định.
   */
  private Map<Long, RosterRow> loadRosters(LocalDate workDate) {
    Map<Long, RosterRow> rosters = new HashMap<>();
    jdbcTemplate.query(
        SQL_ROSTER,
        (RowCallbackHandler)
            rs ->
                rosters.put(
                    rs.getLong("employee_id"),
                    new RosterRow(
                        (Long) rs.getObject("shift_id"),
                        rs.getBoolean("is_day_off"),
                        rs.getBoolean("is_weekly_rest"))),
        java.sql.Date.valueOf(workDate));
    return rosters;
  }

  private Map<Long, List<PunchRecord>> loadPunches(LocalDate workDate) {
    Map<Long, List<PunchRecord>> punches = new HashMap<>();
    jdbcTemplate.query(
        SQL_PUNCHES,
        (RowCallbackHandler)
            rs -> {
              long employeeId = rs.getLong("employee_id");
              Instant time = rs.getTimestamp("punch_time").toInstant();
              punches
                  .computeIfAbsent(employeeId, key -> new ArrayList<>())
                  .add(new PunchRecord(rs.getLong("id"), time, rs.getString("source")));
            },
        java.sql.Date.valueOf(workDate));
    return punches;
  }

  private Map<Long, List<LeaveSpan>> loadLeaves(LocalDate workDate) {
    Map<Long, List<LeaveSpan>> leaves = new HashMap<>();
    jdbcTemplate.query(
        SQL_LEAVES,
        (RowCallbackHandler)
            rs -> {
              long employeeId = rs.getLong("employee_id");
              BigDecimal fraction = rs.getBigDecimal("day_fraction");
              leaves
                  .computeIfAbsent(employeeId, key -> new ArrayList<>())
                  .add(
                      new LeaveSpan(
                          rs.getLong("request_id"),
                          rs.getLong("leave_type_id"),
                          parseSession(rs.getString("session")),
                          fraction == null ? 1.0 : fraction.doubleValue(),
                          rs.getInt("leave_minutes"),
                          rs.getBoolean("is_paid"),
                          rs.getBoolean("count_as_work_day")));
            },
        java.sql.Date.valueOf(workDate));
    return leaves;
  }

  private Map<Long, List<OvertimeApproval>> loadOvertimes(LocalDate workDate) {
    Map<Long, List<OvertimeApproval>> overtimes = new HashMap<>();
    jdbcTemplate.query(
        SQL_OVERTIMES,
        (RowCallbackHandler)
            rs -> {
              int minutes = rs.getInt("minutes");
              if (minutes > 0) {
                overtimes
                    .computeIfAbsent(rs.getLong("employee_id"), key -> new ArrayList<>())
                    .add(new OvertimeApproval(rs.getLong("id"), minutes));
              }
            },
        java.sql.Date.valueOf(workDate));
    return overtimes;
  }

  private Set<Long> loadLockedEmployees(LocalDate workDate) {
    return new HashSet<>(
        jdbcTemplate.queryForList(
            SQL_LOCKED, Long.class, java.sql.Date.valueOf(workDate)));
  }

  private boolean isHoliday(LocalDate workDate) {
    Integer count =
        jdbcTemplate.queryForObject(
            SQL_HOLIDAY, Integer.class,
            properties.getDefaultCompanyId(), java.sql.Date.valueOf(workDate));
    return count != null && count > 0;
  }

  private LeaveSession parseSession(String raw) {
    if (raw == null) {
      return LeaveSession.FULL;
    }
    try {
      return LeaveSession.valueOf(raw.trim().toUpperCase());
    } catch (IllegalArgumentException e) {
      return LeaveSession.FULL;
    }
  }

  // ------------------------------------------------------------------
  // Ghi kết quả
  // ------------------------------------------------------------------

  private Object[] toRow(EmployeeRow employee, DailyCalcResult result) {
    return new Object[] {
      employee.companyId(),
      employee.id(),
      java.sql.Date.valueOf(result.getWorkDate()),
      employee.departmentId(),
      result.getShiftId(),
      result.getDayType().name(),
      toTimestamp(result.getExpectedIn()),
      toTimestamp(result.getExpectedOut()),
      toTimestamp(result.getFirstCheckIn()),
      toTimestamp(result.getLastCheckOut()),
      (short) result.getPunchCount(),
      result.getWorkMinutes(),
      result.getPaidMinutes(),
      result.getBreakMinutes(),
      result.getLateMinutes(),
      result.getEarlyLeaveMinutes(),
      result.getAbsentMinutes(),
      result.getLeaveMinutes(),
      result.getNightMinutes(),
      result.getOtWeekdayMinutes(),
      result.getOtWeeklyRestMinutes(),
      result.getOtHolidayMinutes(),
      result.getOtNightMinutes(),
      result.getOtTotalMinutes(),
      result.getWorkDayValue(),
      result.getLeaveDayValue(),
      result.getLeaveTypeId(),
      result.getStatus().name(),
      result.isHasViolation(),
      result.getAppliedAdjustmentId(),
      result.getAppliedOvertimeId(),
      result.getAppliedLeaveId(),
      result.noteText()
    };
  }

  private Timestamp toTimestamp(Instant instant) {
    return instant == null ? null : Timestamp.from(instant);
  }
}
