package vn.cty.chamcong.domain.enums;

/** Nguồn phát sinh dữ liệu chấm công. */
public enum PunchSource {
    /** Máy chấm công vân tay / khuôn mặt. */
    DEVICE,
    /** Ứng dụng di động kèm GPS và ảnh selfie. */
    MOBILE,
    /** Quét QR hoặc bấm nút trên web nội bộ. */
    WEB_QR,
    /** Nhập từ file Excel. */
    IMPORT,
    /** Quản trị viên nhập tay — luôn kèm audit và lý do. */
    ADMIN,
    /** Hệ thống bên ngoài đẩy qua API. */
    API
}
