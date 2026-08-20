package vn.cty.chamcong.domain.enums;

/** Loại ngày trong lịch làm việc của nhân viên. */
public enum DayType {
    /** Ngày làm việc bình thường theo ca. */
    WORKING,
    /** Ngày nghỉ hằng tuần (Điều 111 BLLĐ) - làm vào ngày này tính OT 200%. */
    WEEKLY_REST,
    /** Ngày lễ, tết - làm vào ngày này tính OT 300%. */
    HOLIDAY,
    /** Ngày nghỉ khác theo lịch phân ca. */
    DAY_OFF
}
