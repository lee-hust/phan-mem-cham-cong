package vn.cty.chamcong.domain.services;

import java.time.LocalDate;

/**
 * Vòng đời kỳ công tháng: mở kỳ, tổng hợp bảng công, chốt kỳ.
 *
 * <p>Chốt kỳ là ranh giới không quay lại được: sau khi chốt, {@code att.attendance_daily} của
 * kỳ đó bị khoá và mọi lần tính lại đều bỏ qua. CLAUDE.md mục 7 và mục 12.
 */
public interface TimesheetPeriodService {

  /** Kết quả một lần tổng hợp kỳ công. */
  record PeriodResult(
      Long periodId, String periodCode, int summaryCount, int lockedDays, String status) {}

  /** Lấy kỳ công theo tháng, tạo mới nếu chưa có. Không tổng hợp gì. */
  Long openPeriod(int year, int month);

  /**
   * Tổng hợp {@code att.attendance_daily} của kỳ thành {@code att.timesheet_summary}.
   *
   * <p>Chạy lại bao nhiêu lần cũng cho cùng kết quả — mỗi nhân viên chỉ có một dòng tổng hợp
   * trong một kỳ, ghi đè bằng {@code ON CONFLICT}.
   */
  PeriodResult buildSummaries(int year, int month);

  /** Khoá kỳ: đặt {@code is_locked = TRUE} cho mọi ngày công trong kỳ và đổi trạng thái kỳ. */
  PeriodResult lockPeriod(int year, int month, Long lockedBy);

  /** Ngày đầu và ngày cuối của kỳ theo tháng dương lịch. */
  static LocalDate firstDay(int year, int month) {
    return LocalDate.of(year, month, 1);
  }

  static LocalDate lastDay(int year, int month) {
    LocalDate first = LocalDate.of(year, month, 1);
    return first.withDayOfMonth(first.lengthOfMonth());
  }

  static String periodCode(int year, int month) {
    return "%04d-%02d".formatted(year, month);
  }
}
