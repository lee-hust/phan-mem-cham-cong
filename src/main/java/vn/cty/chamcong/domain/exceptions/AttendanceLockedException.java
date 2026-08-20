package vn.cty.chamcong.domain.exceptions;

import java.time.LocalDate;

/**
 * Ném khi cố tính lại công của một ngày đã bị khoá kỳ.
 * Nguyên tắc số 6 trong CLAUDE.md: dữ liệu đã khoá thì bất khả xâm phạm.
 */
public class AttendanceLockedException extends RuntimeException {

    private final long employeeId;
    private final LocalDate workDate;

    public AttendanceLockedException(long employeeId, LocalDate workDate) {
        super("Ngày công %s của nhân viên %d đã bị khoá, không được tính lại"
                .formatted(workDate, employeeId));
        this.employeeId = employeeId;
        this.workDate = workDate;
    }

    public long getEmployeeId() {
        return employeeId;
    }

    public LocalDate getWorkDate() {
        return workDate;
    }
}
