package vn.cty.chamcong.domain.calc;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import vn.cty.chamcong.domain.enums.AttendanceStatus;
import vn.cty.chamcong.domain.enums.DayType;

/**
 * Kết quả tính công một ngày — ánh xạ 1-1 sang bản ghi {@code att.attendance_daily}.
 *
 * <p>Mọi số liệu thời gian tính bằng <b>phút</b> (nguyên tắc số 3 trong CLAUDE.md).
 */
public final class DailyCalcResult {

    private final long employeeId;
    private final LocalDate workDate;

    private DayType dayType = DayType.WORKING;
    private Long shiftId;
    private Instant expectedIn;
    private Instant expectedOut;
    private Instant firstCheckIn;
    private Instant lastCheckOut;
    private int punchCount;

    private int workMinutes;
    private int paidMinutes;
    private int breakMinutes;
    private int lateMinutes;
    private int earlyLeaveMinutes;
    private int absentMinutes;
    private int leaveMinutes;
    private int nightMinutes;

    private int otWeekdayMinutes;
    private int otWeeklyRestMinutes;
    private int otHolidayMinutes;
    private int otNightMinutes;
    private int otTotalMinutes;

    private BigDecimal workDayValue = BigDecimal.ZERO;
    private BigDecimal leaveDayValue = BigDecimal.ZERO;
    private Long leaveTypeId;

    private AttendanceStatus status = AttendanceStatus.NOT_CALCULATED;
    private boolean hasViolation;

    private Long appliedAdjustmentId;
    private Long appliedOvertimeId;
    private Long appliedLeaveId;

    private final List<PunchUsage> punchUsages = new ArrayList<>();
    private final List<String> notes = new ArrayList<>();

    public DailyCalcResult(long employeeId, LocalDate workDate) {
        this.employeeId = employeeId;
        this.workDate = workDate;
    }

    /** Tổng ngày công được trả lương của ngày này, tối đa 1.00. */
    public BigDecimal paidDayValue() {
        BigDecimal sum = workDayValue.add(leaveDayValue);
        return sum.compareTo(BigDecimal.ONE) > 0 ? BigDecimal.ONE : sum;
    }

    public void addNote(String note) {
        if (note != null && !note.isBlank()) {
            notes.add(note);
        }
    }

    public String noteText() {
        return notes.isEmpty() ? null : String.join("; ", notes);
    }

    public void addPunchUsage(PunchUsage usage) {
        punchUsages.add(usage);
    }

    // --- getter / setter -------------------------------------------------

    public long getEmployeeId() {
        return employeeId;
    }

    public LocalDate getWorkDate() {
        return workDate;
    }

    public DayType getDayType() {
        return dayType;
    }

    public void setDayType(DayType v) {
        this.dayType = v;
    }

    public Long getShiftId() {
        return shiftId;
    }

    public void setShiftId(Long v) {
        this.shiftId = v;
    }

    public Instant getExpectedIn() {
        return expectedIn;
    }

    public void setExpectedIn(Instant v) {
        this.expectedIn = v;
    }

    public Instant getExpectedOut() {
        return expectedOut;
    }

    public void setExpectedOut(Instant v) {
        this.expectedOut = v;
    }

    public Instant getFirstCheckIn() {
        return firstCheckIn;
    }

    public void setFirstCheckIn(Instant v) {
        this.firstCheckIn = v;
    }

    public Instant getLastCheckOut() {
        return lastCheckOut;
    }

    public void setLastCheckOut(Instant v) {
        this.lastCheckOut = v;
    }

    public int getPunchCount() {
        return punchCount;
    }

    public void setPunchCount(int v) {
        this.punchCount = v;
    }

    public int getWorkMinutes() {
        return workMinutes;
    }

    public void setWorkMinutes(int v) {
        this.workMinutes = v;
    }

    public int getPaidMinutes() {
        return paidMinutes;
    }

    public void setPaidMinutes(int v) {
        this.paidMinutes = v;
    }

    public int getBreakMinutes() {
        return breakMinutes;
    }

    public void setBreakMinutes(int v) {
        this.breakMinutes = v;
    }

    public int getLateMinutes() {
        return lateMinutes;
    }

    public void setLateMinutes(int v) {
        this.lateMinutes = v;
    }

    public int getEarlyLeaveMinutes() {
        return earlyLeaveMinutes;
    }

    public void setEarlyLeaveMinutes(int v) {
        this.earlyLeaveMinutes = v;
    }

    public int getAbsentMinutes() {
        return absentMinutes;
    }

    public void setAbsentMinutes(int v) {
        this.absentMinutes = v;
    }

    public int getLeaveMinutes() {
        return leaveMinutes;
    }

    public void setLeaveMinutes(int v) {
        this.leaveMinutes = v;
    }

    public int getNightMinutes() {
        return nightMinutes;
    }

    public void setNightMinutes(int v) {
        this.nightMinutes = v;
    }

    public int getOtWeekdayMinutes() {
        return otWeekdayMinutes;
    }

    public void setOtWeekdayMinutes(int v) {
        this.otWeekdayMinutes = v;
    }

    public int getOtWeeklyRestMinutes() {
        return otWeeklyRestMinutes;
    }

    public void setOtWeeklyRestMinutes(int v) {
        this.otWeeklyRestMinutes = v;
    }

    public int getOtHolidayMinutes() {
        return otHolidayMinutes;
    }

    public void setOtHolidayMinutes(int v) {
        this.otHolidayMinutes = v;
    }

    public int getOtNightMinutes() {
        return otNightMinutes;
    }

    public void setOtNightMinutes(int v) {
        this.otNightMinutes = v;
    }

    public int getOtTotalMinutes() {
        return otTotalMinutes;
    }

    public void setOtTotalMinutes(int v) {
        this.otTotalMinutes = v;
    }

    public BigDecimal getWorkDayValue() {
        return workDayValue;
    }

    public void setWorkDayValue(BigDecimal v) {
        this.workDayValue = v;
    }

    public BigDecimal getLeaveDayValue() {
        return leaveDayValue;
    }

    public void setLeaveDayValue(BigDecimal v) {
        this.leaveDayValue = v;
    }

    public Long getLeaveTypeId() {
        return leaveTypeId;
    }

    public void setLeaveTypeId(Long v) {
        this.leaveTypeId = v;
    }

    public AttendanceStatus getStatus() {
        return status;
    }

    public void setStatus(AttendanceStatus v) {
        this.status = v;
    }

    public boolean isHasViolation() {
        return hasViolation;
    }

    public void setHasViolation(boolean v) {
        this.hasViolation = v;
    }

    public Long getAppliedAdjustmentId() {
        return appliedAdjustmentId;
    }

    public void setAppliedAdjustmentId(Long v) {
        this.appliedAdjustmentId = v;
    }

    public Long getAppliedOvertimeId() {
        return appliedOvertimeId;
    }

    public void setAppliedOvertimeId(Long v) {
        this.appliedOvertimeId = v;
    }

    public Long getAppliedLeaveId() {
        return appliedLeaveId;
    }

    public void setAppliedLeaveId(Long v) {
        this.appliedLeaveId = v;
    }

    public List<PunchUsage> getPunchUsages() {
        return punchUsages;
    }

    public List<String> getNotes() {
        return notes;
    }

    @Override
    public String toString() {
        return "DailyCalcResult{emp=%d, date=%s, status=%s, work=%d', late=%d', early=%d', ot=%d', night=%d', day=%s}"
                .formatted(employeeId, workDate, status, workMinutes, lateMinutes,
                        earlyLeaveMinutes, otTotalMinutes, nightMinutes, workDayValue);
    }
}
