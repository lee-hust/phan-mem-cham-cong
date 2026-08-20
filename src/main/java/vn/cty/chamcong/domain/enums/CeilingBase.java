package vn.cty.chamcong.domain.enums;

/** Căn cứ xác định trần tiền lương đóng bảo hiểm. */
public enum CeilingBase {
    /** Bội số của mức tham chiếu — áp cho BHXH, BHYT. */
    REFERENCE,
    /** Bội số của lương tối thiểu vùng — áp cho BHTN. */
    MIN_WAGE_REGION,
    /** Không có trần. */
    NONE
}
