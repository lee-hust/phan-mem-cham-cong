package vn.cty.chamcong.domain.calc;

import java.time.LocalDate;
import java.time.ZoneId;
import vn.cty.chamcong.domain.enums.LeaveSession;

/**
 * Phần nghỉ phép đã được duyệt áp cho một ngày — bản chiếu của {@code att.leave_request_day}.
 *
 * @param requestId      id đơn nghỉ, ghi vào attendance_daily.applied_leave_id
 * @param leaveTypeId    loại nghỉ
 * @param session        buổi nghỉ, dùng để suy ra khoảng thời gian được miễn tính đi muộn/về sớm
 * @param dayFraction    1.00 nghỉ cả ngày, 0.50 nghỉ nửa ngày
 * @param minutes        số phút nghỉ quy đổi
 * @param paid           có hưởng lương không
 * @param countAsWorkDay có tính là ngày công không
 */
public record LeaveSpan(long requestId,
                        long leaveTypeId,
                        LeaveSession session,
                        double dayFraction,
                        int minutes,
                        boolean paid,
                        boolean countAsWorkDay) {

    public LeaveSpan {
        session = session == null ? LeaveSession.FULL : session;
    }

    public static LeaveSpan fullDay(long requestId, long leaveTypeId, int standardWorkMinutes) {
        return new LeaveSpan(requestId, leaveTypeId, LeaveSession.FULL, 1.0,
                standardWorkMinutes, true, true);
    }

    public static LeaveSpan morning(long requestId, long leaveTypeId, int standardWorkMinutes) {
        return new LeaveSpan(requestId, leaveTypeId, LeaveSession.MORNING, 0.5,
                standardWorkMinutes / 2, true, true);
    }

    public static LeaveSpan afternoon(long requestId, long leaveTypeId, int standardWorkMinutes) {
        return new LeaveSpan(requestId, leaveTypeId, LeaveSession.AFTERNOON, 0.5,
                standardWorkMinutes / 2, true, true);
    }

    /**
     * Khoảng thời gian trong ca mà nhân viên được miễn có mặt do nghỉ phép.
     * Trả về null nếu ngày đó không có ca.
     */
    public TimeRange coverage(ShiftSpec shift, LocalDate workDate, ZoneId zone) {
        if (shift == null) {
            return null;
        }
        TimeRange shiftWindow = shift.shiftWindow(workDate, zone);
        TimeRange mainBreak = shift.mainBreak(workDate, zone);
        return switch (session) {
            case FULL -> shiftWindow;
            case MORNING -> new TimeRange(shiftWindow.from(), mainBreak.from());
            case AFTERNOON -> new TimeRange(mainBreak.to(), shiftWindow.to());
        };
    }
}
