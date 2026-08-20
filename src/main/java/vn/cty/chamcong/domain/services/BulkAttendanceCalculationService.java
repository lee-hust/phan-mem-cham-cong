package vn.cty.chamcong.domain.services;

import java.time.LocalDate;

/**
 * Tính công hàng loạt cho toàn bộ nhân viên trong một ngày.
 *
 * <p>Khác {@link DailyCalculationService} ở chỗ truy vấn: lớp kia nạp dữ liệu cho MỘT nhân viên
 * bằng khoảng bảy câu lệnh, nhân với 2.000 người thành 14.000 lượt đi lại database cho mỗi ngày.
 * Lớp này nạp dữ liệu của CẢ NGÀY bằng đúng bảy câu, chạy engine trong bộ nhớ rồi ghi kết quả
 * bằng một lệnh ghi theo lô. Một năm dữ liệu vì thế tính bằng phút thay vì bằng giờ.
 *
 * <p>Luật nghiệp vụ không thay đổi một dòng nào — vẫn gọi đúng {@code DailyCalculator} mà
 * {@link DailyCalculationService} dùng, nên hai đường cho ra cùng con số.
 */
public interface BulkAttendanceCalculationService {

  /** Kết quả một lần tính hàng loạt. */
  record BulkResult(int calculated, int lockedSkipped, int failed, int daysProcessed) {

    public static BulkResult empty() {
      return new BulkResult(0, 0, 0, 0);
    }

    public BulkResult plus(BulkResult other) {
      return new BulkResult(
          calculated + other.calculated,
          lockedSkipped + other.lockedSkipped,
          failed + other.failed,
          daysProcessed + other.daysProcessed);
    }

    public int total() {
      return calculated + lockedSkipped + failed;
    }
  }

  /** Tính công cho mọi nhân viên đang làm việc trong đúng một ngày. */
  BulkResult calculateDay(LocalDate workDate);

  /** Tính công cho mọi nhân viên trong một khoảng ngày, mỗi ngày một transaction riêng. */
  BulkResult calculateRange(LocalDate fromDate, LocalDate toDate);
}
