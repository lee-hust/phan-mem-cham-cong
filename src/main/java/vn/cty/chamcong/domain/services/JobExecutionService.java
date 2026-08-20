package vn.cty.chamcong.domain.services;

import java.util.function.Function;
import vn.cty.chamcong.domain.entities.JobExecution;

/**
 * Ghi nhật ký mọi lần chạy job vào {@code sys.job_execution}.
 *
 * <p>Bắt buộc với mọi job theo lịch — docs/01 mục 7.
 */
public interface JobExecutionService {

  /** Kết quả một lần chạy: số bản ghi xử lý được, số lỗi, và mô tả ngắn để đọc trong nhật ký. */
  record JobOutcome(int processed, int errors, String message) {

    public static JobOutcome of(int processed) {
      return new JobOutcome(processed, 0, null);
    }

    public static JobOutcome of(int processed, String message) {
      return new JobOutcome(processed, 0, message);
    }

    public static JobOutcome of(int processed, int errors, String message) {
      return new JobOutcome(processed, errors, message);
    }
  }

  /**
   * Chạy một job và ghi nhật ký đầy đủ vòng đời: mở bản ghi RUNNING trước, đóng lại thành
   * SUCCESS / PARTIAL / FAILED sau, kể cả khi thân job ném ngoại lệ.
   *
   * @param jobName tên job, dùng luôn làm khoá tra cứu trong nhật ký
   * @param params mô tả tham số đầu vào để sau này đọc lại biết job chạy với gì
   * @param body thân job, nhận vào bản ghi nhật ký đang mở
   * @return bản ghi nhật ký đã đóng
   */
  JobExecution run(String jobName, String params, Function<JobExecution, JobOutcome> body);

  /** Đánh dấu các bản ghi RUNNING bị treo quá lâu (ứng dụng chết giữa chừng) thành FAILED. */
  int markStaleAsFailed(int olderThanMinutes);
}
