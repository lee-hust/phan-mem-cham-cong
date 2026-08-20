package vn.cty.chamcong.domain.enums;

/** Cách xử lý ngày thiếu punch theo sys.config attendance.missing_punch_policy. */
public enum MissingPunchPolicy {
    /** Đánh dấu MISSING_PUNCH, chờ nhân viên giải trình. */
    FLAG,
    /** Tính vắng ngay. */
    ABSENT
}
