package vn.cty.chamcong.domain.services.impl;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.cty.chamcong.config.AppProperties;
import vn.cty.chamcong.domain.exceptions.ErrorMessageOm;
import vn.cty.chamcong.domain.exceptions.ExceptionOm;
import vn.cty.chamcong.domain.services.SimulationService;

/**
 * Sinh dữ liệu chấm công mô phỏng bằng JDBC batch.
 *
 * <p><b>Vì sao không dùng JPA.</b> Một năm cho 2.000 nhân viên là khoảng 730.000 dòng phân ca
 * và gần 2 triệu dòng punch. Qua Hibernate, mỗi dòng là một thực thể được quản lý trong
 * persistence context; bộ nhớ phình theo số dòng và tốc độ tụt xuống vài trăm bản ghi mỗi giây.
 * Với {@code JdbcTemplate.batchUpdate} thì mỗi ngày (2.000 nhân viên) mất chưa tới một giây.
 *
 * <p><b>Vì sao dữ liệu lặp lại được.</b> Mỗi nhân viên trong mỗi ngày có một bộ sinh số ngẫu
 * nhiên riêng, gieo từ {@code (seed, employeeId, epochDay)}. Chạy lại cùng một ngày cho ra
 * đúng cùng dữ liệu — cần thiết để so sánh kết quả tính công trước và sau khi sửa engine.
 *
 * <p><b>Phân bố mô phỏng.</b> Xác suất đi muộn, về sớm, nghỉ, tăng ca lấy từ
 * {@code app.simulation.*}. Nhân viên hành chính làm ca HC thứ Hai đến thứ Sáu; công nhân
 * xoay ba ca theo tuần và nghỉ Chủ nhật. Ai cũng đúng giờ thì bộ dữ liệu vô dụng — không có
 * gì để báo cáo thống kê.
 */
@Slf4j
@Service
public class SimulationServiceImpl implements SimulationService {

  /** Ngưỡng gom bản ghi trước khi đẩy xuống database. */
  private static final int PUNCH_INSERT_BATCH = 2000;

  private static final String SQL_INSERT_ROSTER =
      "INSERT INTO att.roster (employee_id, work_date, shift_id, is_day_off, is_weekly_rest, source, note) "
          + "VALUES (?, ?, ?, ?, ?, 'SCHEDULE', 'Sinh bởi runner mô phỏng') "
          + "ON CONFLICT (employee_id, work_date) DO NOTHING";

  private static final String SQL_INSERT_PUNCH =
      "INSERT INTO att.raw_punch (company_id, employee_id, device_id, enroll_no, punch_time, "
          + "work_date, source, punch_type, verify_mode, is_valid, dedupe_hash, created_at) "
          + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, TRUE, ?, now()) "
          + "ON CONFLICT (punch_time, dedupe_hash) DO NOTHING";

  private static final String SQL_INSERT_EMPLOYEE =
      "INSERT INTO org.employee (company_id, employee_code, full_name, gender, date_of_birth, "
          + "phone, work_email, branch_id, department_id, position_id, hire_date, "
          + "employment_status, employee_type, allow_mobile_checkin, exempt_from_timekeeping, is_active) "
          + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'OFFICIAL', ?, ?, FALSE, TRUE) "
          + "ON CONFLICT (company_id, employee_code) DO NOTHING";

  private static final String SQL_INSERT_CONTRACT =
      "INSERT INTO org.employee_contract (employee_id, contract_no, contract_type, start_date, "
          + "end_date, signed_date, base_salary, insurance_salary, salary_rate, status) "
          + "SELECT e.id, ?, 'INDEFINITE', e.hire_date, NULL, e.hire_date, ?, ?, 1.0000, 'ACTIVE' "
          + "FROM org.employee e WHERE e.company_id = ? AND e.employee_code = ? "
          + "ON CONFLICT (contract_no) DO NOTHING";

  private static final String SQL_LOAD_PROFILES =
      "SELECT e.id, e.employee_code, e.department_id, e.branch_id, p.job_level "
          + "FROM org.employee e LEFT JOIN org.job_position p ON p.id = e.position_id "
          + "WHERE e.company_id = ? AND e.is_active = TRUE AND e.exempt_from_timekeeping = FALSE "
          + "ORDER BY e.id";

  /**
   * Sinh một đơn nghỉ phép năm đã duyệt kèm dòng chi tiết ngày, trong MỘT lệnh.
   *
   * <p>Dùng CTE ghi dữ liệu của PostgreSQL: {@code INSERT ... RETURNING id} ở mệnh đề WITH rồi
   * dùng chính id đó cho bảng chi tiết. Nếu tách hai lệnh thì phải lấy khoá sinh tự động về
   * ứng dụng cho từng dòng, không thể chạy theo lô.
   *
   * <p>Idempotent: chạy lại cùng ngày thì {@code request_no} trùng, {@code RETURNING} không trả
   * dòng nào nên bảng chi tiết cũng không thêm gì.
   */
  private static final String SQL_INSERT_LEAVE =
      """
      WITH r AS (
          INSERT INTO att.leave_request (
              request_no, employee_id, leave_type_id, from_date, from_session,
              to_date, to_session, total_days, reason, status, submitted_at, completed_at)
          VALUES (?, ?, ?, ?, 'FULL', ?, 'FULL', 1.00, ?, 'APPROVED', now(), now())
          ON CONFLICT (request_no) DO NOTHING
          RETURNING id
      )
      INSERT INTO att.leave_request_day (
          request_id, leave_date, session, day_fraction, leave_minutes, shift_id)
      SELECT r.id, ?, 'FULL', 1.00, ?, ? FROM r
      """;

  private static final String SQL_ANNUAL_LEAVE_TYPE_ID =
      "SELECT id FROM att.leave_type WHERE code = 'ANNUAL' AND is_active = TRUE";

  private static final String SQL_LOAD_SHIFTS =
      "SELECT id, code, start_time, end_time, cross_midnight, standard_work_minutes "
          + "FROM att.shift WHERE is_active = TRUE";

  private static final String SQL_HOLIDAY_DATES =
      "SELECT holiday_date FROM att.holiday WHERE company_id = ? AND holiday_date BETWEEN ? AND ?";

  /** Ca hành chính, dùng cho nhân viên văn phòng và làm ca dự phòng. */
  private static final String SHIFT_OFFICE = "HC";

  /** Ca xoay vòng cho công nhân sản xuất. */
  private static final List<String> ROTATING_SHIFTS = List.of("CA1", "CA2", "CA3");

  private static final String[] HO = {
    "Nguyễn", "Trần", "Lê", "Phạm", "Hoàng", "Huỳnh", "Phan", "Vũ", "Võ", "Đặng",
    "Bùi", "Đỗ", "Hồ", "Ngô", "Dương", "Lý"
  };
  private static final String[] DEM_NAM = {"Văn", "Hữu", "Đức", "Quang", "Minh", "Thanh", "Công"};
  private static final String[] DEM_NU = {"Thị", "Thu", "Ngọc", "Thanh", "Kim", "Hồng", "Mỹ"};
  private static final String[] TEN = {
    "An", "Bình", "Cường", "Dũng", "Giang", "Hà", "Hải", "Hạnh", "Hùng", "Hương",
    "Khánh", "Lan", "Linh", "Long", "Mai", "Nam", "Nga", "Ngân", "Nhung", "Phong",
    "Phương", "Quân", "Quỳnh", "Sơn", "Tâm", "Thảo", "Thắng", "Trang", "Trung", "Tuấn"
  };

  private final JdbcTemplate jdbcTemplate;
  private final AppProperties properties;

  public SimulationServiceImpl(JdbcTemplate jdbcTemplate, AppProperties properties) {
    this.jdbcTemplate = jdbcTemplate;
    this.properties = properties;
  }

  // ------------------------------------------------------------------
  // Hồ sơ mô phỏng của một nhân viên
  // ------------------------------------------------------------------

  /**
   * Thuộc tính cần cho việc sinh dữ liệu của một nhân viên.
   *
   * @param officeWorker true = hành chính (ca HC, nghỉ thứ Bảy Chủ nhật); false = công nhân
   *     xoay ba ca, nghỉ Chủ nhật
   * @param discipline hệ số kỷ luật 0,5–1,5: càng cao càng ít đi muộn. Không có hệ số này thì
   *     mọi nhân viên đi muộn như nhau và báo cáo xếp hạng trở nên vô nghĩa.
   */
  private record SimProfile(
      long employeeId, String employeeCode, Long departmentId, Long branchId,
      boolean officeWorker, double discipline) {}

  private record ShiftInfo(
      long id, String code, LocalTime start, LocalTime end,
      boolean crossMidnight, int standardWorkMinutes) {}

  // ------------------------------------------------------------------
  // API công khai
  // ------------------------------------------------------------------

  @Override
  @Transactional
  public SimulationSummary seedEmployees(int target) {
    assertEnabled();
    Long companyId = properties.getDefaultCompanyId();

    Integer existing =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM org.employee WHERE company_id = ? AND is_active = TRUE",
            Integer.class, companyId);
    int current = existing == null ? 0 : existing;
    if (current >= target) {
      log.info("Đã có {} nhân viên, không cần tạo thêm (mục tiêu {})", current, target);
      return SimulationSummary.empty(null, null);
    }

    List<Long> departmentIds =
        jdbcTemplate.queryForList(
            "SELECT id FROM org.department WHERE company_id = ? AND is_active = TRUE ORDER BY id",
            Long.class, companyId);
    List<Long> branchIds =
        jdbcTemplate.queryForList(
            "SELECT id FROM org.branch WHERE company_id = ? ORDER BY id", Long.class, companyId);
    List<Long> positionIds =
        jdbcTemplate.queryForList(
            "SELECT id FROM org.job_position WHERE is_active = TRUE ORDER BY job_level DESC",
            Long.class);

    if (departmentIds.isEmpty() || branchIds.isEmpty() || positionIds.isEmpty()) {
      throw new ExceptionOm(
          ErrorMessageOm.NOT_FOUND,
          "Thiếu danh mục phòng ban, chi nhánh hoặc chức danh — chạy migration V6 trước.");
    }

    int toCreate = target - current;
    Random random = new Random(properties.getSimulation().getRandomSeed());
    List<Object[]> employeeRows = new ArrayList<>(toCreate);
    List<Object[]> contractRows = new ArrayList<>(toCreate);

    for (int i = 0; i < toCreate; i++) {
      int serial = current + i + 1;
      String code = "NV%05d".formatted(serial);
      boolean male = random.nextBoolean();
      String fullName = randomName(random, male);
      Long departmentId = departmentIds.get(random.nextInt(departmentIds.size()));
      Long branchId = branchIds.get(random.nextInt(branchIds.size()));
      // Phần lớn là nhân viên và công nhân; cấp quản lý chiếm thiểu số như doanh nghiệp thật
      Long positionId = positionIds.get(pickPositionIndex(random, positionIds.size()));
      LocalDate hireDate = LocalDate.now().minusDays(180 + random.nextInt(2200));
      boolean officeWorker = serial % 5 != 0 && serial % 5 != 1;

      employeeRows.add(
          new Object[] {
            companyId, code, fullName, male ? "MALE" : "FEMALE",
            java.sql.Date.valueOf(LocalDate.of(1980 + random.nextInt(25),
                1 + random.nextInt(12), 1 + random.nextInt(28))),
            "09%08d".formatted(random.nextInt(100_000_000)),
            "%s@congty.vn".formatted(code.toLowerCase()),
            branchId, departmentId, positionId,
            java.sql.Date.valueOf(hireDate),
            officeWorker ? "FULLTIME" : "FULLTIME",
            officeWorker
          });

      long baseSalary = randomBaseSalary(random, officeWorker);
      contractRows.add(
          new Object[] {
            "HD-%s".formatted(code), baseSalary, Math.min(baseSalary, 46_800_000L),
            companyId, code
          });
    }

    jdbcTemplate.batchUpdate(SQL_INSERT_EMPLOYEE, employeeRows);
    jdbcTemplate.batchUpdate(SQL_INSERT_CONTRACT, contractRows);
    log.info("Đã tạo {} nhân viên mô phỏng (từ {} lên {})", toCreate, current, target);

    return new SimulationSummary(toCreate, 0, 0, 0, 0, null, null);
  }

  @Override
  @Transactional
  public SimulationSummary generateDay(LocalDate workDate) {
    assertEnabled();
    List<SimProfile> profiles = loadProfiles();
    Map<String, ShiftInfo> shifts = loadShifts();
    List<LocalDate> holidays = loadHolidays(workDate, workDate);
    return generateOneDay(workDate, profiles, shifts, holidays.contains(workDate));
  }

  @Override
  public SimulationSummary generateRange(LocalDate fromDate, LocalDate toDate) {
    assertEnabled();
    if (fromDate.isAfter(toDate)) {
      throw new ExceptionOm(
          ErrorMessageOm.VALIDATION_FAILED, "Ngày bắt đầu phải nhỏ hơn hoặc bằng ngày kết thúc");
    }

    List<SimProfile> profiles = loadProfiles();
    Map<String, ShiftInfo> shifts = loadShifts();
    List<LocalDate> holidays = loadHolidays(fromDate, toDate);
    log.info(
        "Bắt đầu sinh dữ liệu {} → {} cho {} nhân viên ({} ngày lễ trong khoảng)",
        fromDate, toDate, profiles.size(), holidays.size());

    SimulationSummary total = SimulationSummary.empty(fromDate, toDate);
    for (LocalDate date = fromDate; !date.isAfter(toDate); date = date.plusDays(1)) {
      total = total.plus(generateOneDay(date, profiles, shifts, holidays.contains(date)));
      if (date.getDayOfMonth() == 1) {
        log.info("… đã sinh tới {} — luỹ kế {} bản ghi", date, total.totalRows());
      }
    }

    log.info(
        "Hoàn tất sinh dữ liệu {} → {}: {} phân ca, {} punch trong {} ngày",
        fromDate, toDate, total.rostersCreated(), total.punchesCreated(), total.daysProcessed());
    return total;
  }

  @Override
  public SimulationSummary generateFullYear(int year) {
    assertEnabled();
    SimulationSummary seeded = seedEmployees(properties.getSimulation().getEmployeeTarget());
    SimulationSummary generated =
        generateRange(LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31));
    return new SimulationSummary(
        seeded.employeesCreated(),
        generated.rostersCreated(),
        generated.punchesCreated(),
        generated.leaveRequestsCreated(),
        generated.daysProcessed(),
        generated.fromDate(),
        generated.toDate());
  }

  // ------------------------------------------------------------------
  // Sinh dữ liệu một ngày
  // ------------------------------------------------------------------

  private SimulationSummary generateOneDay(
      LocalDate workDate, List<SimProfile> profiles, Map<String, ShiftInfo> shifts, boolean holiday) {

    ZoneId zone = properties.zoneId();
    AppProperties.Simulation config = properties.getSimulation();
    Long companyId = properties.getDefaultCompanyId();
    Long annualLeaveTypeId = annualLeaveTypeId();
    int flushThreshold = Math.max(500, config.getBatchSize() * 2);

    List<Object[]> rosterRows = new ArrayList<>(profiles.size());
    List<Object[]> punchRows = new ArrayList<>(profiles.size() * 3);
    List<Object[]> leaveRows = new ArrayList<>();
    int punchCount = 0;

    for (SimProfile profile : profiles) {
      Random random = randomFor(config.getRandomSeed(), profile.employeeId(), workDate);

      // Ca mà nhân viên này LÀM Ở NGÀY NÀY nếu phải đi làm — luôn khác null.
      // Tách khỏi việc hôm đó có phải ngày nghỉ hay không, vì ngay cả ngày nghỉ tuần vẫn
      // cần biết khung giờ ca để đặt punch làm thêm cho hợp lý.
      ShiftInfo shift = baseShift(profile, workDate, shifts);
      boolean weeklyRest = isWeeklyRest(profile, workDate);

      rosterRows.add(
          new Object[] {
            profile.employeeId(),
            java.sql.Date.valueOf(workDate),
            weeklyRest ? null : shift.id(),
            weeklyRest,
            weeklyRest,
          });

      if (weeklyRest || holiday) {
        // Ngày nghỉ: đa số không tới công ty, một số ít đi làm thêm.
        // Trước đây nhánh này đòi shift != null trong khi ngày nghỉ tuần được định nghĩa
        // bằng chính shift == null, nên OT ngày nghỉ tuần không bao giờ được sinh và cột
        // ot_weekly_rest_minutes vĩnh viễn bằng 0.
        if (random.nextDouble() < config.getOvertimeProbability() / 3) {
          punchCount +=
              appendOvertimeOnRestDay(punchRows, profile, workDate, shift, zone, random, companyId);
        }
        continue;
      }

      double roll = random.nextDouble();

      // Vắng không phép: không punch, không đơn từ
      if (roll < config.getAbsentProbability()) {
        continue;
      }

      // Nghỉ phép năm: không punch, NHƯNG phải có đơn đã duyệt.
      // Thiếu đơn thì engine thấy ngày làm việc trống trơn và đánh ABSENT, làm thống kê
      // "xin nghỉ" bằng 0 còn tỷ lệ vắng bị thổi lên.
      if (roll < config.getAbsentProbability() + config.getLeaveProbability()
          && annualLeaveTypeId != null) {
        leaveRows.add(leaveRow(profile, workDate, annualLeaveTypeId, shift));
        continue;
      }

      punchCount +=
          appendWorkingDayPunches(punchRows, profile, workDate, shift, zone, random, config, companyId);

      if (punchRows.size() >= flushThreshold) {
        jdbcTemplate.batchUpdate(SQL_INSERT_PUNCH, punchRows);
        punchRows.clear();
      }
    }

    if (!rosterRows.isEmpty()) {
      jdbcTemplate.batchUpdate(SQL_INSERT_ROSTER, rosterRows);
    }
    if (!punchRows.isEmpty()) {
      jdbcTemplate.batchUpdate(SQL_INSERT_PUNCH, punchRows);
    }
    if (!leaveRows.isEmpty()) {
      jdbcTemplate.batchUpdate(SQL_INSERT_LEAVE, leaveRows);
    }

    // Đếm theo số dòng ĐÃ GỬI chứ không theo mảng kết quả của batchUpdate: với ON CONFLICT
    // DO NOTHING, driver PostgreSQL có thể trả SUCCESS_NO_INFO (-2) và con số sẽ luôn ra 0.
    return new SimulationSummary(
        0, rosterRows.size(), punchCount, leaveRows.size(), 1, workDate, workDate);
  }

  /** Một đơn nghỉ phép năm trọn ngày, đã duyệt sẵn. */
  private Object[] leaveRow(
      SimProfile profile, LocalDate workDate, Long leaveTypeId, ShiftInfo shift) {
    java.sql.Date date = java.sql.Date.valueOf(workDate);
    return new Object[] {
      "NP-%s-%s".formatted(profile.employeeCode(), workDate.toString().replace("-", "")),
      profile.employeeId(),
      leaveTypeId,
      date,
      date,
      "Nghỉ phép năm (dữ liệu mô phỏng)",
      date,
      shift.standardWorkMinutes(),
      shift.id()
    };
  }

  /** Id của loại nghỉ ANNUAL; {@code null} nếu danh mục chưa seed. */
  private Long annualLeaveTypeId() {
    List<Long> ids = jdbcTemplate.queryForList(SQL_ANNUAL_LEAVE_TYPE_ID, Long.class);
    if (ids.isEmpty()) {
      log.warn("Không tìm thấy loại nghỉ ANNUAL — bỏ qua việc sinh đơn nghỉ phép");
      return null;
    }
    return ids.get(0);
  }

  /**
   * Sinh punch cho một ngày làm việc bình thường.
   *
   * <p>Thứ tự quyết định: quên chấm công → đi muộn → về sớm hoặc tăng ca. Một ngày không thể
   * vừa về sớm vừa tăng ca, nên hai nhánh này loại trừ nhau.
   */
  private int appendWorkingDayPunches(
      List<Object[]> rows, SimProfile profile, LocalDate workDate, ShiftInfo shift,
      ZoneId zone, Random random, AppProperties.Simulation config, Long companyId) {

    ZonedDateTime shiftStart = ZonedDateTime.of(workDate, shift.start(), zone);
    LocalDate endDate = shift.crossMidnight() ? workDate.plusDays(1) : workDate;
    ZonedDateTime shiftEnd = ZonedDateTime.of(endDate, shift.end(), zone);

    // Hệ số kỷ luật kéo giãn hoặc thu hẹp xác suất vi phạm của từng người
    double lateChance = config.getLateProbability() / profile.discipline();
    double earlyChance = config.getEarlyLeaveProbability() / profile.discipline();

    boolean missingPunch = random.nextDouble() < config.getMissingPunchProbability();
    boolean late = random.nextDouble() < lateChance;
    boolean earlyLeave = !late && random.nextDouble() < earlyChance;
    boolean overtime = !earlyLeave && random.nextDouble() < config.getOvertimeProbability();

    int inOffset =
        late
            ? 1 + random.nextInt(config.getMaxLateMinutes())
            : -(2 + random.nextInt(25)); // tới sớm 2–27 phút
    int outOffset =
        earlyLeave
            ? -(1 + random.nextInt(config.getMaxEarlyLeaveMinutes()))
            : overtime
                ? 30 + random.nextInt(config.getMaxOvertimeMinutes() - 30)
                : random.nextInt(20);

    int written = 0;
    if (!missingPunch || random.nextBoolean()) {
      rows.add(punchRow(profile, workDate, shiftStart.plusMinutes(inOffset).toInstant(), "IN", companyId, random));
      written++;
    }
    if (!missingPunch) {
      rows.add(punchRow(profile, workDate, shiftEnd.plusMinutes(outOffset).toInstant(), "OUT", companyId, random));
      written++;
    }
    return written;
  }

  /** Ngày nghỉ mà vẫn đi làm: một cặp punch ngắn 2–5 tiếng, để engine ghi nhận OT ngày nghỉ. */
  private int appendOvertimeOnRestDay(
      List<Object[]> rows, SimProfile profile, LocalDate workDate, ShiftInfo shift,
      ZoneId zone, Random random, Long companyId) {

    ZonedDateTime start = ZonedDateTime.of(workDate, shift.start(), zone).plusMinutes(random.nextInt(60));
    ZonedDateTime end = start.plusMinutes(120 + random.nextInt(180));
    rows.add(punchRow(profile, workDate, start.toInstant(), "IN", companyId, random));
    rows.add(punchRow(profile, workDate, end.toInstant(), "OUT", companyId, random));
    return 2;
  }

  private Object[] punchRow(
      SimProfile profile, LocalDate workDate, Instant punchTime, String punchType,
      Long companyId, Random random) {

    String source = random.nextInt(10) < 8 ? "DEVICE" : "MOBILE";
    String verifyMode = "DEVICE".equals(source) ? "FINGER" : "GPS";
    Long deviceId = "DEVICE".equals(source) ? 1L + (profile.employeeId() % 10) : null;

    return new Object[] {
      companyId,
      profile.employeeId(),
      deviceId,
      profile.employeeCode(),
      Timestamp.from(punchTime),
      java.sql.Date.valueOf(workDate),
      source,
      punchType,
      verifyMode,
      dedupeHash(profile.employeeId(), deviceId, punchTime, source)
    };
  }

  // ------------------------------------------------------------------
  // Nạp dữ liệu nền
  // ------------------------------------------------------------------

  private List<SimProfile> loadProfiles() {
    Long companyId = properties.getDefaultCompanyId();
    List<SimProfile> profiles =
        jdbcTemplate.query(
            SQL_LOAD_PROFILES,
            (rs, rowNum) -> {
              long id = rs.getLong("id");
              String code = rs.getString("employee_code");
              Long departmentId = (Long) rs.getObject("department_id");
              Long branchId = (Long) rs.getObject("branch_id");
              int jobLevel = rs.getInt("job_level");
              boolean office = jobLevel >= 3 || id % 5 >= 2;
              // Kỷ luật suy ra từ id nên cố định theo từng người qua mọi lần chạy
              double discipline = 0.5 + ((id * 37) % 100) / 100.0;
              return new SimProfile(id, code, departmentId, branchId, office, discipline);
            },
            companyId);

    if (profiles.isEmpty()) {
      throw new ExceptionOm(
          ErrorMessageOm.NOT_FOUND,
          "Chưa có nhân viên nào để sinh dữ liệu — gọi seedEmployees trước.");
    }
    return profiles;
  }

  private Map<String, ShiftInfo> loadShifts() {
    List<ShiftInfo> shifts =
        jdbcTemplate.query(
            SQL_LOAD_SHIFTS,
            (rs, rowNum) ->
                new ShiftInfo(
                    rs.getLong("id"),
                    rs.getString("code"),
                    rs.getTime("start_time").toLocalTime(),
                    rs.getTime("end_time").toLocalTime(),
                    rs.getBoolean("cross_midnight"),
                    rs.getInt("standard_work_minutes")));

    if (shifts.isEmpty()) {
      throw new ExceptionOm(
          ErrorMessageOm.NOT_FOUND, "Chưa có ca làm việc nào trong att.shift — chạy migration V4.");
    }
    Map<String, ShiftInfo> byCode =
        shifts.stream().collect(Collectors.toMap(ShiftInfo::code, s -> s, (a, b) -> a));

    // Thiếu một mã ca thì phải dừng ngay chứ không được đi tiếp. Trước đây thiếu mã HC sẽ làm
    // baseShift trả null, mọi nhân viên hành chính bị đánh dấu nghỉ tuần suốt cả năm mà không
    // có một dòng cảnh báo nào — sai âm thầm là kiểu sai tệ nhất.
    List<String> required = new ArrayList<>();
    required.add(SHIFT_OFFICE);
    required.addAll(ROTATING_SHIFTS);
    List<String> missing = required.stream().filter(code -> !byCode.containsKey(code)).toList();
    if (!missing.isEmpty()) {
      throw new ExceptionOm(
          ErrorMessageOm.NOT_FOUND,
          "Danh mục ca thiếu mã bắt buộc %s — runner mô phỏng cần đủ các ca này."
              .formatted(String.join(", ", missing)));
    }
    return byCode;
  }

  private List<LocalDate> loadHolidays(LocalDate from, LocalDate to) {
    return jdbcTemplate.queryForList(
        SQL_HOLIDAY_DATES,
        LocalDate.class,
        properties.getDefaultCompanyId(),
        java.sql.Date.valueOf(from),
        java.sql.Date.valueOf(to));
  }

  /**
   * Ca mà nhân viên này làm nếu hôm đó phải đi làm. <b>Luôn khác null.</b>
   *
   * <p>Hành chính: ca {@code HC}. Công nhân: xoay {@code CA1 → CA2 → CA3} theo tuần để ai cũng
   * có lúc làm ca đêm.
   *
   * <p>Tách hẳn khỏi việc hôm đó có phải ngày nghỉ hay không. Gộp hai việc lại — trả null để
   * ngụ ý ngày nghỉ — chính là nguyên nhân khiến OT ngày nghỉ tuần không bao giờ được sinh,
   * và khiến một mã ca bị thiếu trong danh mục âm thầm biến cả năm thành ngày nghỉ.
   */
  private ShiftInfo baseShift(SimProfile profile, LocalDate date, Map<String, ShiftInfo> shifts) {
    if (profile.officeWorker()) {
      return shifts.get(SHIFT_OFFICE);
    }
    int weekIndex = date.getDayOfYear() / 7;
    String code =
        ROTATING_SHIFTS.get((int) ((weekIndex + profile.employeeId()) % ROTATING_SHIFTS.size()));
    return shifts.getOrDefault(code, shifts.get(SHIFT_OFFICE));
  }

  /** Hành chính nghỉ thứ Bảy và Chủ nhật; công nhân xoay ca chỉ nghỉ Chủ nhật. */
  private boolean isWeeklyRest(SimProfile profile, LocalDate date) {
    DayOfWeek dow = date.getDayOfWeek();
    if (profile.officeWorker()) {
      return dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY;
    }
    return dow == DayOfWeek.SUNDAY;
  }

  // ------------------------------------------------------------------
  // Tiện ích
  // ------------------------------------------------------------------

  private void assertEnabled() {
    if (!properties.getSimulation().isEnabled()) {
      throw new ExceptionOm(
          ErrorMessageOm.ACCESS_DENIED,
          "Runner mô phỏng đang tắt. Bật app.simulation.enabled=true và CHỈ bật trên môi trường thử nghiệm.");
    }
  }

  /**
   * Bộ sinh ngẫu nhiên cố định theo (nhân viên, ngày) để dữ liệu lặp lại được.
   *
   * <p>Hạt giống được trộn bằng hàm hoàn tất kiểu murmur3 chứ không ghép tuyến tính.
   * {@code java.util.Random} chỉ xáo hạt giống bằng một phép XOR rồi lấy giá trị theo công thức
   * tuyến tính, nên với các hạt giống chênh nhau theo cấp số cộng — đúng cái mà
   * {@code seed*31 + employeeId*1_000_003 + epochDay} tạo ra — thì <b>lần rút đầu tiên</b> của
   * các nhân viên trong cùng một ngày bị tương quan mạnh.
   *
   * <p>Điều đó quan trọng vì lần rút đầu tiên chính là lần quyết định vắng mặt hay nghỉ phép.
   * Đo thực tế trên 49 nhân viên × 7 ngày: ghép tuyến tính cho 21 ngày vắng trong khi kỳ vọng
   * là 6,9; trộn hạt giống còn 12. Ở quy mô 2.000 người × 365 ngày sai lệch tự tan (1,903% so
   * với 1,986%), nhưng chạy thử quy mô nhỏ — cách người ta hay dùng để kiểm chứng — sẽ cho
   * những con số vô lý và làm mất niềm tin vào cả bộ dữ liệu.
   *
   * <p>Vẫn hoàn toàn xác định: cùng (seed, nhân viên, ngày) luôn cho cùng một chuỗi số.
   */
  private Random randomFor(long seed, long employeeId, LocalDate date) {
    long mixed = seed * 6364136223846793005L + employeeId;
    mixed ^= mixed >>> 33;
    mixed = mixed * 0xff51afd7ed558ccdL + date.toEpochDay();
    mixed ^= mixed >>> 33;
    mixed *= 0xc4ceb9fe1a85ec53L;
    mixed ^= mixed >>> 33;
    return new Random(mixed);
  }

  private String dedupeHash(long employeeId, Long deviceId, Instant punchTime, String source) {
    String raw =
        "%d|%s|%d|%s".formatted(employeeId, deviceId == null ? "" : deviceId,
            punchTime.getEpochSecond(), source);
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      return HexFormat.of().formatHex(digest.digest(raw.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("JVM không hỗ trợ SHA-256", e);
    }
  }

  private String randomName(Random random, boolean male) {
    String ho = HO[random.nextInt(HO.length)];
    String dem = male ? DEM_NAM[random.nextInt(DEM_NAM.length)] : DEM_NU[random.nextInt(DEM_NU.length)];
    String ten = TEN[random.nextInt(TEN.length)];
    return "%s %s %s".formatted(ho, dem, ten);
  }

  /** Cấp càng cao càng hiếm: chỉ số nhỏ (cấp cao) chỉ rơi vào khoảng 10% trường hợp. */
  private int pickPositionIndex(Random random, int size) {
    double roll = random.nextDouble();
    if (roll < 0.03) {
      return random.nextInt(Math.min(2, size));
    }
    if (roll < 0.15) {
      return Math.min(2 + random.nextInt(2), size - 1);
    }
    return Math.min(4 + random.nextInt(Math.max(1, size - 4)), size - 1);
  }

  private long randomBaseSalary(Random random, boolean officeWorker) {
    long base = officeWorker ? 12_000_000L : 8_500_000L;
    long spread = officeWorker ? 18_000_000L : 6_000_000L;
    return base + (long) (random.nextDouble() * spread) / 100_000L * 100_000L;
  }
}
