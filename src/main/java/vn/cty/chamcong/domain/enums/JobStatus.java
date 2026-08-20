package vn.cty.chamcong.domain.enums;

/** Trạng thái một lần chạy job theo lịch, ghi vào {@code sys.job_execution}. */
public enum JobStatus {

  /** Đang chạy, chưa kết thúc. */
  RUNNING,

  /** Kết thúc, không bản ghi nào lỗi. */
  SUCCESS,

  /** Kết thúc nhưng có bản ghi lỗi; phần còn lại vẫn được xử lý. */
  PARTIAL,

  /** Dừng giữa chừng vì ngoại lệ không xử lý được. */
  FAILED
}
