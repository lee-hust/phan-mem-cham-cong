package vn.cty.chamcong.domain.enums;

/** Trạng thái công của một ngày. Giá trị khớp CHECK constraint của att.attendance_daily.status. */
public enum AttendanceStatus {
    NOT_CALCULATED,
    NORMAL,
    LATE,
    EARLY_LEAVE,
    LATE_AND_EARLY,
    MISSING_PUNCH,
    ABSENT,
    ON_LEAVE,
    DAY_OFF,
    HOLIDAY,
    BUSINESS_TRIP
}
