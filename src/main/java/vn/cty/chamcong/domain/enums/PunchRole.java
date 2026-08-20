package vn.cty.chamcong.domain.enums;

/** Vai trò của một punch sau khi ghép cặp - lưu vào att.attendance_daily_punch để truy vết. */
public enum PunchRole {
    CHECK_IN,
    CHECK_OUT,
    BREAK_OUT,
    BREAK_IN,
    /** Punch bị bỏ qua (trùng lặp, ngoài cửa sổ ca, hoặc dư thừa). */
    IGNORED
}
