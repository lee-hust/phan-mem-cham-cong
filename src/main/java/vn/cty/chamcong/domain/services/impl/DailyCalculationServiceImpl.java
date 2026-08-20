package vn.cty.chamcong.domain.services.impl;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.cty.chamcong.domain.entities.RawPunch;
import vn.cty.chamcong.domain.repositories.RawPunchRepository;
import vn.cty.chamcong.config.AppProperties;
import vn.cty.chamcong.domain.exceptions.ExceptionOm;
import vn.cty.chamcong.domain.exceptions.ErrorMessageOm;
import vn.cty.chamcong.domain.entities.Employee;
import vn.cty.chamcong.domain.repositories.EmployeeRepository;
import vn.cty.chamcong.domain.entities.AdjustmentRequest;
import vn.cty.chamcong.domain.entities.LeaveType;
import vn.cty.chamcong.domain.entities.OvertimeRequest;
import vn.cty.chamcong.domain.repositories.AdjustmentRequestRepository;
import vn.cty.chamcong.domain.repositories.ApprovedLeaveDayView;
import vn.cty.chamcong.domain.repositories.LeaveRequestDayRepository;
import vn.cty.chamcong.domain.repositories.LeaveTypeRepository;
import vn.cty.chamcong.domain.repositories.OvertimeRequestRepository;
import vn.cty.chamcong.domain.entities.Holiday;
import vn.cty.chamcong.domain.entities.Roster;
import vn.cty.chamcong.domain.entities.Shift;
import vn.cty.chamcong.domain.repositories.HolidayRepository;
import vn.cty.chamcong.domain.repositories.RosterRepository;
import vn.cty.chamcong.domain.repositories.ShiftRepository;
import vn.cty.chamcong.domain.entities.AttendanceDaily;
import vn.cty.chamcong.domain.calc.*;
import vn.cty.chamcong.domain.enums.*;
import vn.cty.chamcong.domain.exceptions.AttendanceLockedException;
import vn.cty.chamcong.domain.services.CalcConfigService;
import vn.cty.chamcong.domain.services.DailyCalculationService;
import vn.cty.chamcong.domain.repositories.AttendanceDailyRepository;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Nối engine tính công thuần với database.
 *
 * <p>Lớp này chỉ tính <b>một nhân viên trong một ngày</b>. Việc chạy theo lô nằm ở
 * {@code TimesheetRecalculationService} để mỗi ngày thực sự có transaction riêng —
 * gọi vòng lặp ngay trong lớp này sẽ đi tắt qua proxy và làm cả lô dùng chung một transaction.
 *
 * <p>Trách nhiệm của lớp này chỉ có ba việc: <b>gom dữ liệu</b> đầu vào, <b>gọi engine</b>,
 * và <b>ghi kết quả</b>. Không có một dòng luật nghiệp vụ nào ở đây — toàn bộ nằm trong
 * {@link DailyCalculator}. Nhờ ranh giới này, luật tính công kiểm thử được mà không cần database.
 */
@Service
public class DailyCalculationServiceImpl implements DailyCalculationService {

    private static final Logger log = LoggerFactory.getLogger(DailyCalculationService.class);

    private final EmployeeRepository employeeRepository;
    private final RosterRepository rosterRepository;
    private final ShiftRepository shiftRepository;
    private final HolidayRepository holidayRepository;
    private final RawPunchRepository rawPunchRepository;
    private final LeaveRequestDayRepository leaveDayRepository;
    private final LeaveTypeRepository leaveTypeRepository;
    private final OvertimeRequestRepository overtimeRepository;
    private final AdjustmentRequestRepository adjustmentRepository;
    private final AttendanceDailyRepository dailyRepository;
    private final CalcConfigService calcConfigService;
    private final AppProperties properties;
    private final DailyCalculator calculator = new DailyCalculator();

    public DailyCalculationServiceImpl(EmployeeRepository employeeRepository,
                                   RosterRepository rosterRepository,
                                   ShiftRepository shiftRepository,
                                   HolidayRepository holidayRepository,
                                   RawPunchRepository rawPunchRepository,
                                   LeaveRequestDayRepository leaveDayRepository,
                                   LeaveTypeRepository leaveTypeRepository,
                                   OvertimeRequestRepository overtimeRepository,
                                   AdjustmentRequestRepository adjustmentRepository,
                                   AttendanceDailyRepository dailyRepository,
                                   CalcConfigService calcConfigService,
                                   AppProperties properties) {
        this.employeeRepository = employeeRepository;
        this.rosterRepository = rosterRepository;
        this.shiftRepository = shiftRepository;
        this.holidayRepository = holidayRepository;
        this.rawPunchRepository = rawPunchRepository;
        this.leaveDayRepository = leaveDayRepository;
        this.leaveTypeRepository = leaveTypeRepository;
        this.overtimeRepository = overtimeRepository;
        this.adjustmentRepository = adjustmentRepository;
        this.dailyRepository = dailyRepository;
        this.calcConfigService = calcConfigService;
        this.properties = properties;
    }

    // ------------------------------------------------------------------
    // API công khai
    // ------------------------------------------------------------------

    /**
     * Tính lại công một nhân viên trong một ngày và ghi đè kết quả cũ.
     *
     * @throws AttendanceLockedException nếu ngày đó thuộc kỳ công đã chốt
     */
    @Override
    @Transactional
    public AttendanceDaily calculate(Long employeeId, LocalDate workDate) {
        Employee employee = employeeRepository.findById(employeeId)
                .orElseThrow(() -> new ExceptionOm(ErrorMessageOm.EMPLOYEE_NOT_FOUND,
                        "Không tìm thấy nhân viên id=" + employeeId));

        AttendanceDaily existing = dailyRepository
                .findByEmployeeIdAndWorkDate(employeeId, workDate)
                .orElse(null);

        if (existing != null && existing.isLocked()) {
            throw new AttendanceLockedException(employeeId, workDate);
        }

        DailyCalcInput input = buildInput(employee, workDate);
        DailyCalcResult result = calculator.calculate(input);
        return persist(employee, existing, result);
    }

    // ------------------------------------------------------------------
    // Gom dữ liệu đầu vào
    // ------------------------------------------------------------------

    private DailyCalcInput buildInput(Employee employee, LocalDate workDate) {
        ZoneId zone = properties.zoneId();
        Long employeeId = employee.getId();

        RosterDay rosterDay = resolveRosterDay(employee, workDate);
        ShiftSpec shift = rosterDay.shift();

        DailyCalcInput.Builder builder = DailyCalcInput.builder(employeeId, workDate)
                .zone(zone)
                .roster(rosterDay)
                .config(calcConfigService.get())
                .punches(loadPunches(employeeId, workDate, shift, zone))
                .leaves(loadLeaves(employeeId, workDate, shift))
                .overtimes(loadOvertimes(employeeId, workDate));

        loadAdjustment(employeeId, workDate).ifPresent(builder::adjustment);
        return builder.build();
    }

    /**
     * Xác định loại ngày và ca làm việc.
     *
     * <p>Thứ tự ưu tiên: ngày lễ đè lên mọi thứ, sau đó đến phân ca trong {@code att.roster}.
     * Không có phân ca thì coi như ngày nghỉ — engine sẽ vẫn tính OT nếu nhân viên có đi làm.
     */
    private RosterDay resolveRosterDay(Employee employee, LocalDate workDate) {
        Optional<Holiday> holiday = holidayRepository
                .findByCompanyIdAndHolidayDate(employee.getCompanyId(), workDate);

        Optional<Roster> roster = rosterRepository
                .findByEmployeeIdAndWorkDate(employee.getId(), workDate);

        ShiftSpec shift = roster.map(Roster::getShiftId)
                .flatMap(shiftRepository::findWithBreaksById)
                .map(Shift::toSpec)
                .orElse(null);

        if (holiday.isPresent()) {
            return new RosterDay(DayType.HOLIDAY, shift);
        }
        if (roster.isEmpty()) {
            return RosterDay.dayOff();
        }
        Roster r = roster.get();
        if (r.isDayOff()) {
            return new RosterDay(r.isWeeklyRest() ? DayType.WEEKLY_REST : DayType.DAY_OFF, null);
        }
        if (shift == null) {
            log.warn("Phân ca của nhân viên {} ngày {} trỏ tới ca không tồn tại (shiftId={})",
                    employee.getId(), workDate, r.getShiftId());
            return RosterDay.dayOff();
        }
        return RosterDay.working(shift);
    }

    /**
     * Lấy punch trong cửa sổ nhận của ca.
     *
     * <p>Khi ngày không có ca (nghỉ, lễ), lấy trọn ngày lịch cộng đệm 6 tiếng hai đầu để
     * không bỏ sót ca đêm phát sinh ngoài kế hoạch.
     */
    private List<PunchRecord> loadPunches(Long employeeId, LocalDate workDate,
                                          ShiftSpec shift, ZoneId zone) {
        Instant from;
        Instant to;
        if (shift != null) {
            TimeRange window = shift.punchWindow(workDate, zone);
            from = window.from();
            to = window.to();
        } else {
            from = ZonedDateTime.of(workDate.atStartOfDay(), zone).toInstant()
                    .minusSeconds(6 * 3600L);
            to = ZonedDateTime.of(workDate.plusDays(1).atStartOfDay(), zone).toInstant()
                    .plusSeconds(6 * 3600L);
        }

        return rawPunchRepository.findValidInRange(employeeId, from, to).stream()
                .map(this::toPunchRecord)
                .toList();
    }

    private PunchRecord toPunchRecord(RawPunch punch) {
        return new PunchRecord(punch.getId(), punch.getPunchTime(), punch.getSource());
    }

    private List<LeaveSpan> loadLeaves(Long employeeId, LocalDate workDate, ShiftSpec shift) {
        List<ApprovedLeaveDayView> days =
                leaveDayRepository.findApproved(employeeId, workDate, workDate);
        if (days.isEmpty()) {
            return List.of();
        }

        Map<Long, LeaveType> typesById = new HashMap<>();
        leaveTypeRepository.findAll().forEach(t -> typesById.put(t.getId(), t));

        int standardMinutes = shift != null ? shift.standardWorkMinutes() : 480;
        List<LeaveSpan> spans = new ArrayList<>(days.size());

        for (ApprovedLeaveDayView day : days) {
            LeaveSession session = parseSession(day.session());
            double fraction = day.dayFraction() == null ? 1.0 : day.dayFraction().doubleValue();
            int minutes = (day.leaveMinutes() != null && day.leaveMinutes() > 0)
                    ? day.leaveMinutes()
                    : (int) Math.round(standardMinutes * fraction);

            LeaveType type = typesById.get(day.leaveTypeId());
            boolean paid = type == null || type.isPaid();
            boolean countAsWorkDay = type == null || type.isCountAsWorkDay();

            spans.add(new LeaveSpan(day.requestId(),
                    day.leaveTypeId() == null ? 0L : day.leaveTypeId(),
                    session, fraction, minutes, paid, countAsWorkDay));
        }
        return spans;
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

    private List<OvertimeApproval> loadOvertimes(Long employeeId, LocalDate workDate) {
        List<OvertimeRequest> requests = overtimeRepository
                .findApproved(employeeId, workDate, workDate);
        List<OvertimeApproval> approvals = new ArrayList<>(requests.size());
        for (OvertimeRequest r : requests) {
            int minutes = r.getApprovedMinutes() != null
                    ? r.getApprovedMinutes()
                    : r.getPlannedMinutes();
            if (minutes > 0) {
                approvals.add(new OvertimeApproval(r.getId(), minutes));
            }
        }
        return approvals;
    }

    /** Đơn giải trình mới nhất được duyệt cho ngày đó. */
    private Optional<AdjustmentOverride> loadAdjustment(Long employeeId, LocalDate workDate) {
        List<AdjustmentRequest> requests = adjustmentRepository
                .findApproved(employeeId, workDate, workDate);
        if (requests.isEmpty()) {
            return Optional.empty();
        }
        AdjustmentRequest latest = requests.get(0);
        if (latest.getProposedCheckIn() == null && latest.getProposedCheckOut() == null) {
            return Optional.empty();
        }
        return Optional.of(new AdjustmentOverride(latest.getId(),
                latest.getProposedCheckIn(), latest.getProposedCheckOut()));
    }

    // ------------------------------------------------------------------
    // Ghi kết quả
    // ------------------------------------------------------------------

    private AttendanceDaily persist(Employee employee, AttendanceDaily existing,
                                    DailyCalcResult result) {
        AttendanceDaily entity = existing != null ? existing : new AttendanceDaily();

        if (existing == null) {
            entity.setEmployeeId(employee.getId());
            entity.setWorkDate(result.getWorkDate());
            entity.setCompanyId(employee.getCompanyId());
        }
        entity.setDepartmentId(employee.getDepartmentId());
        entity.setShiftId(result.getShiftId());
        entity.setDayType(result.getDayType());
        entity.setExpectedIn(result.getExpectedIn());
        entity.setExpectedOut(result.getExpectedOut());
        entity.setFirstCheckIn(result.getFirstCheckIn());
        entity.setLastCheckOut(result.getLastCheckOut());
        entity.setPunchCount((short) result.getPunchCount());

        entity.setWorkMinutes(result.getWorkMinutes());
        entity.setPaidMinutes(result.getPaidMinutes());
        entity.setBreakMinutes(result.getBreakMinutes());
        entity.setLateMinutes(result.getLateMinutes());
        entity.setEarlyLeaveMinutes(result.getEarlyLeaveMinutes());
        entity.setAbsentMinutes(result.getAbsentMinutes());
        entity.setLeaveMinutes(result.getLeaveMinutes());
        entity.setNightMinutes(result.getNightMinutes());

        entity.setOtWeekdayMinutes(result.getOtWeekdayMinutes());
        entity.setOtWeeklyRestMinutes(result.getOtWeeklyRestMinutes());
        entity.setOtHolidayMinutes(result.getOtHolidayMinutes());
        entity.setOtNightMinutes(result.getOtNightMinutes());
        entity.setOtTotalMinutes(result.getOtTotalMinutes());

        entity.setWorkDayValue(result.getWorkDayValue());
        entity.setLeaveDayValue(result.getLeaveDayValue());
        entity.setLeaveTypeId(result.getLeaveTypeId());

        entity.setStatus(result.getStatus());
        entity.setHasViolation(result.isHasViolation());
        entity.setAppliedAdjustmentId(result.getAppliedAdjustmentId());
        entity.setAppliedOvertimeId(result.getAppliedOvertimeId());
        entity.setAppliedLeaveId(result.getAppliedLeaveId());

        entity.setCalcVersion(entity.getCalcVersion() + 1);
        entity.setCalculatedAt(OffsetDateTime.now());
        entity.setUpdatedAt(OffsetDateTime.now());
        entity.setNote(result.noteText());

        return dailyRepository.save(entity);
    }
}
