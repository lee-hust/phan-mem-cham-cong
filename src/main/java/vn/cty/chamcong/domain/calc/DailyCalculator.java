package vn.cty.chamcong.domain.calc;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import vn.cty.chamcong.domain.enums.AttendanceStatus;
import vn.cty.chamcong.domain.enums.DayType;
import vn.cty.chamcong.domain.enums.MissingPunchPolicy;
import vn.cty.chamcong.domain.exceptions.AttendanceLockedException;

/**
 * Engine tính công một nhân viên trong một ngày — trái tim của hệ thống.
 *
 * <p><b>Bất biến quan trọng nhất:</b> hàm {@link #calculate(DailyCalcInput)} là thuần tuý và
 * idempotent. Cùng một input luôn cho ra cùng một output; không đọc database, không đọc đồng hồ
 * hệ thống, không có trạng thái nội bộ. Nhờ vậy có thể tính lại toàn bộ lịch sử công bất cứ lúc nào.
 *
 * <p>Toàn bộ luật nghiệp vụ hiện thực ở đây được đặc tả trong CLAUDE.md mục 3 và mục 4.
 */
public final class DailyCalculator {

    private static final BigDecimal FULL_DAY = new BigDecimal("1.00");
    private static final BigDecimal HALF_DAY = new BigDecimal("0.50");
    private static final BigDecimal ZERO_DAY = new BigDecimal("0.00");

    public DailyCalcResult calculate(DailyCalcInput in) {
        if (in.locked()) {
            throw new AttendanceLockedException(in.employeeId(), in.workDate());
        }

        DailyCalcResult r = new DailyCalcResult(in.employeeId(), in.workDate());
        ZoneId zone = in.zone();
        LocalDate workDate = in.workDate();
        RosterDay roster = in.roster();
        ShiftSpec shift = roster.shift();
        CalcConfig cfg = in.config();

        r.setDayType(roster.dayType());
        if (shift != null) {
            r.setShiftId(shift.id());
            r.setExpectedIn(shift.expectedIn(workDate, zone));
            r.setExpectedOut(shift.expectedOut(workDate, zone));
        }

        applyLeave(r, in, shift, workDate, zone);

        // --- Bước 1: lọc trùng, cắt theo cửa sổ ca, ghép cặp --------------
        List<PunchRecord> deduped = PunchPairing.dedupe(in.punches(), cfg.duplicateWindowSeconds());
        List<PunchRecord> inWindow = shift == null
                ? deduped
                : PunchPairing.filterWindow(deduped, shift.punchWindow(workDate, zone));
        PunchPairing.Result paired = PunchPairing.pair(inWindow, cfg.pairStrategy());
        r.setPunchCount(inWindow.size());
        paired.usages().forEach(r::addPunchUsage);

        // --- Bước 2: áp đơn giải trình đã duyệt (ghi đè giờ) --------------
        Instant checkIn = paired.checkIn();
        Instant checkOut = paired.checkOut();
        List<TimeRange> workedRanges = new ArrayList<>(paired.workedRanges());

        AdjustmentOverride adj = in.adjustment();
        if (adj != null && (adj.hasCheckIn() || adj.hasCheckOut())) {
            Instant effIn = adj.hasCheckIn() ? adj.checkIn() : checkIn;
            Instant effOut = adj.hasCheckOut() ? adj.checkOut() : checkOut;
            if (effIn != null && effOut != null && effOut.isAfter(effIn)) {
                checkIn = effIn;
                checkOut = effOut;
                workedRanges = new ArrayList<>(List.of(new TimeRange(effIn, effOut)));
                r.setAppliedAdjustmentId(adj.requestId());
                r.addNote("Đã áp đơn giải trình #" + adj.requestId());
            }
        }

        r.setFirstCheckIn(checkIn);
        r.setLastCheckOut(checkOut);

        boolean hasPair = !workedRanges.isEmpty();

        // --- Bước 3: số phút làm việc, nghỉ giữa ca ----------------------
        long workMinutes = 0;
        long breakMinutes = 0;
        if (hasPair) {
            if (shift != null) {
                TimeRange shiftWindow = shift.shiftWindow(workDate, zone);
                List<TimeRange> clipped = clip(workedRanges, shiftWindow);
                long raw = TimeRange.totalMinutes(clipped);
                breakMinutes = shift.unpaidBreakMinutes(clipped, workDate, zone);
                workMinutes = Math.max(0, raw - breakMinutes);
            } else {
                // Ngày nghỉ / ngày lễ không phân ca: toàn bộ thời gian có mặt là thời gian làm việc
                workMinutes = TimeRange.totalMinutes(workedRanges);
            }
        }
        r.setWorkMinutes((int) workMinutes);
        r.setBreakMinutes((int) breakMinutes);

        // --- Bước 4: đi muộn, về sớm (chỉ áp cho ngày làm việc) ----------
        if (shift != null && roster.dayType() == DayType.WORKING && hasPair) {
            computeLateAndEarly(r, in, shift, workDate, zone, checkIn, checkOut);
        }

        // --- Bước 5: giờ làm ban đêm -------------------------------------
        r.setNightMinutes((int) NightCalculator.nightMinutes(workedRanges, zone, cfg));

        // --- Bước 6: tăng ca ---------------------------------------------
        computeOvertime(r, in, shift, workDate, zone, workedRanges);

        // --- Bước 7: quy đổi ngày công, vắng mặt, trạng thái -------------
        computeDayValue(r, shift, roster.dayType());

        if (roster.dayType() == DayType.WORKING && shift != null) {
            long absent = shift.standardWorkMinutes() - workMinutes - r.getLeaveMinutes();
            r.setAbsentMinutes((int) Math.max(0, absent));
        }
        r.setPaidMinutes(r.getWorkMinutes() + paidLeaveMinutes(in));

        r.setStatus(determineStatus(r, in, roster.dayType(), hasPair, inWindow.isEmpty()));
        r.setHasViolation(isViolation(r.getStatus()));
        return r;
    }

    // ------------------------------------------------------------------
    // Các bước con
    // ------------------------------------------------------------------

    private void applyLeave(DailyCalcResult r, DailyCalcInput in, ShiftSpec shift,
                            LocalDate workDate, ZoneId zone) {
        if (in.leaves().isEmpty()) {
            return;
        }
        double fraction = 0;
        int minutes = 0;
        for (LeaveSpan l : in.leaves()) {
            fraction += l.dayFraction();
            minutes += l.minutes();
        }
        fraction = Math.min(1.0, fraction);
        LeaveSpan first = in.leaves().get(0);
        r.setLeaveDayValue(BigDecimal.valueOf(fraction).setScale(2, java.math.RoundingMode.HALF_UP));
        r.setLeaveMinutes(minutes);
        r.setLeaveTypeId(first.leaveTypeId());
        r.setAppliedLeaveId(first.requestId());
    }

    private int paidLeaveMinutes(DailyCalcInput in) {
        int total = 0;
        for (LeaveSpan l : in.leaves()) {
            if (l.paid()) {
                total += l.minutes();
            }
        }
        return total;
    }

    /**
     * Đi muộn / về sớm tính trên mốc kỳ vọng đã lùi theo phần nghỉ phép được duyệt,
     * và <b>không tính</b> phần thời gian rơi vào giờ nghỉ giữa ca.
     *
     * <p>Nhờ vậy nghỉ phép buổi sáng rồi vào làm lúc 13:00 không bị coi là đi muộn.
     */
    private void computeLateAndEarly(DailyCalcResult r, DailyCalcInput in, ShiftSpec shift,
                                     LocalDate workDate, ZoneId zone,
                                     Instant checkIn, Instant checkOut) {
        Instant expectedIn = shift.expectedIn(workDate, zone);
        Instant expectedOut = shift.expectedOut(workDate, zone);

        for (LeaveSpan l : in.leaves()) {
            TimeRange cover = l.coverage(shift, workDate, zone);
            if (cover == null) {
                continue;
            }
            if (!cover.from().isAfter(expectedIn) && cover.to().isAfter(expectedIn)) {
                expectedIn = cover.to();
            }
            if (!cover.to().isBefore(expectedOut) && cover.from().isBefore(expectedOut)) {
                expectedOut = cover.from();
            }
        }

        List<TimeRange> breaks = shift.unpaidBreakRanges(workDate, zone);

        if (checkIn != null && checkIn.isAfter(expectedIn)) {
            long gap = netMinutes(new TimeRange(expectedIn, checkIn), breaks);
            r.setLateMinutes((int) Math.max(0, gap - shift.lateGraceMinutes()));
        }
        if (checkOut != null && checkOut.isBefore(expectedOut)) {
            long gap = netMinutes(new TimeRange(checkOut, expectedOut), breaks);
            r.setEarlyLeaveMinutes((int) Math.max(0, gap - shift.earlyLeaveGraceMinutes()));
        }
    }

    /** Số phút của khoảng sau khi loại phần rơi vào các khoảng nghỉ giữa ca. */
    private long netMinutes(TimeRange range, List<TimeRange> breaks) {
        long total = range.minutes();
        for (TimeRange b : breaks) {
            total -= range.overlapMinutes(b);
        }
        return Math.max(0, total);
    }

    private void computeOvertime(DailyCalcResult r, DailyCalcInput in, ShiftSpec shift,
                                 LocalDate workDate, ZoneId zone, List<TimeRange> workedRanges) {
        if (workedRanges.isEmpty()) {
            return;
        }
        CalcConfig cfg = in.config();
        DayType dayType = in.roster().dayType();
        List<TimeRange> otRanges = new ArrayList<>();

        if (dayType == DayType.WORKING && shift != null) {
            TimeRange shiftWindow = shift.shiftWindow(workDate, zone);
            for (TimeRange worked : workedRanges) {
                for (TimeRange outside : worked.subtract(shiftWindow)) {
                    boolean before = outside.to().compareTo(shiftWindow.from()) <= 0;
                    if (before ? shift.allowOtBefore() : shift.allowOtAfter()) {
                        otRanges.add(outside);
                    }
                }
            }
        } else {
            // Ngày nghỉ hằng tuần, ngày lễ, ngày nghỉ khác: toàn bộ giờ làm là tăng ca
            otRanges.addAll(workedRanges);
        }

        long rawOt = TimeRange.totalMinutes(otRanges);
        int minOt = shift != null ? shift.otMinMinutes() : 0;
        if (rawOt > 0 && rawOt < minOt) {
            r.addNote("Bỏ qua %d phút ngoài ca vì dưới ngưỡng tối thiểu %d phút".formatted(rawOt, minOt));
            return;
        }
        if (rawOt <= 0) {
            return;
        }

        boolean requireRequest = shift == null || shift.otRequireRequest();
        if (requireRequest) {
            long approved = 0;
            Long firstRequestId = null;
            for (OvertimeApproval ot : in.overtimes()) {
                approved += ot.approvedMinutes();
                if (firstRequestId == null) {
                    firstRequestId = ot.requestId();
                }
            }
            if (approved <= 0) {
                r.addNote("Có %d phút ngoài ca nhưng không có đơn tăng ca được duyệt".formatted(rawOt));
                return;
            }
            if (rawOt > approved) {
                r.addNote("Cắt tăng ca từ %d còn %d phút theo đơn được duyệt".formatted(rawOt, approved));
                otRanges = TimeRange.capTotalMinutes(otRanges, approved);
            }
            r.setAppliedOvertimeId(firstRequestId);
        }

        long rounded = cfg.applyRounding(TimeRange.totalMinutes(otRanges));
        otRanges = TimeRange.capTotalMinutes(otRanges, rounded);
        int otTotal = (int) TimeRange.totalMinutes(otRanges);
        if (otTotal <= 0) {
            return;
        }

        switch (dayType) {
            case WEEKLY_REST -> r.setOtWeeklyRestMinutes(otTotal);
            case HOLIDAY -> r.setOtHolidayMinutes(otTotal);
            // Ngày nghỉ không phải ngày nghỉ hằng tuần vẫn áp hệ số ngày thường theo Điều 98.1.a
            case WORKING, DAY_OFF -> r.setOtWeekdayMinutes(otTotal);
        }
        r.setOtTotalMinutes(otTotal);
        r.setOtNightMinutes((int) NightCalculator.nightMinutes(otRanges, zone, cfg));
    }

    /**
     * Quy đổi ngày công dựa trên <b>số phút làm việc thực tế</b>.
     *
     * <p>Phần nghỉ phép được cộng riêng qua {@code leaveDayValue}; nhờ vậy nghỉ nửa ngày rồi
     * làm nửa ngày cho ra 0,5 công làm + 0,5 công phép = 1,0 ngày được trả lương.
     */
    private void computeDayValue(DailyCalcResult r, ShiftSpec shift, DayType dayType) {
        if (shift == null || dayType != DayType.WORKING) {
            r.setWorkDayValue(ZERO_DAY);
            return;
        }
        int worked = r.getWorkMinutes();
        if (worked >= shift.minMinutesFullDay()) {
            r.setWorkDayValue(FULL_DAY);
        } else if (worked >= shift.minMinutesHalfDay()) {
            r.setWorkDayValue(HALF_DAY);
        } else {
            r.setWorkDayValue(ZERO_DAY);
        }
    }

    private AttendanceStatus determineStatus(DailyCalcResult r, DailyCalcInput in, DayType dayType,
                                             boolean hasPair, boolean noPunchAtAll) {
        boolean worked = r.getWorkMinutes() > 0 || r.getOtTotalMinutes() > 0;

        if (dayType == DayType.HOLIDAY) {
            return worked ? AttendanceStatus.NORMAL : AttendanceStatus.HOLIDAY;
        }
        if (dayType == DayType.WEEKLY_REST || dayType == DayType.DAY_OFF) {
            return worked ? AttendanceStatus.NORMAL : AttendanceStatus.DAY_OFF;
        }

        // Ngày làm việc
        if (in.businessTrip()) {
            return AttendanceStatus.BUSINESS_TRIP;
        }
        boolean fullDayLeave = r.getLeaveDayValue().compareTo(FULL_DAY) >= 0;
        if (fullDayLeave && !worked) {
            return AttendanceStatus.ON_LEAVE;
        }
        if (noPunchAtAll) {
            return r.getLeaveDayValue().signum() > 0
                    ? AttendanceStatus.ON_LEAVE
                    : AttendanceStatus.ABSENT;
        }
        if (!hasPair) {
            return in.config().missingPunchPolicy() == MissingPunchPolicy.ABSENT
                    ? AttendanceStatus.ABSENT
                    : AttendanceStatus.MISSING_PUNCH;
        }
        boolean late = r.getLateMinutes() > 0;
        boolean early = r.getEarlyLeaveMinutes() > 0;
        if (late && early) {
            return AttendanceStatus.LATE_AND_EARLY;
        }
        if (late) {
            return AttendanceStatus.LATE;
        }
        if (early) {
            return AttendanceStatus.EARLY_LEAVE;
        }
        return AttendanceStatus.NORMAL;
    }

    private boolean isViolation(AttendanceStatus status) {
        return switch (status) {
            case LATE, EARLY_LEAVE, LATE_AND_EARLY, MISSING_PUNCH, ABSENT -> true;
            default -> false;
        };
    }

    private List<TimeRange> clip(List<TimeRange> ranges, TimeRange window) {
        List<TimeRange> result = new ArrayList<>();
        for (TimeRange r : ranges) {
            TimeRange i = r.intersect(window);
            if (i != null) {
                result.add(i);
            }
        }
        return result;
    }

    /** Tiện ích: số phút giữa hai mốc, không âm. */
    static long minutesBetween(Instant from, Instant to) {
        if (from == null || to == null || !to.isAfter(from)) {
            return 0;
        }
        return Duration.between(from, to).toMinutes();
    }
}
