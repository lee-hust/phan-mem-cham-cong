package vn.cty.chamcong.domain.services;

/**
 * Tổng hợp thống kê chuyên cần và lương ở ba cấp, theo hai chu kỳ.
 *
 * <p>Ba cấp: từng nhân viên, từng phòng ban, toàn công ty. Hai chu kỳ: tháng và năm.
 *
 * <p>Toàn bộ phép cộng dồn chạy trong PostgreSQL bằng {@code INSERT ... SELECT ... GROUP BY}.
 * Với 730.000 dòng công một năm, kéo hết lên JVM để cộng là không khả thi; database làm cùng
 * việc đó trong vài giây và không tốn bộ nhớ ứng dụng.
 *
 * <p>Mọi phương thức đều idempotent: xoá sạch chu kỳ rồi ghi lại, nên chạy lại bao nhiêu lần
 * cũng cho cùng kết quả và không bao giờ sinh dòng trùng.
 */
public interface ReportService {

  /** Số dòng báo cáo đã ghi, tách theo cấp. */
  record ReportResult(
      String periodKey, int employeeRows, int departmentRows, int companyRows) {

    public int total() {
      return employeeRows + departmentRows + companyRows;
    }

    public static ReportResult empty(String periodKey) {
      return new ReportResult(periodKey, 0, 0, 0);
    }
  }

  /** Thống kê chuyên cần một tháng, cả ba cấp. */
  ReportResult buildAttendanceMonthly(int year, int month);

  /** Thống kê chuyên cần cả năm, cả ba cấp. Tính thẳng từ bảng công, không cộng lại từ tháng. */
  ReportResult buildAttendanceYearly(int year);

  /** Thống kê lương một tháng, cả ba cấp. */
  ReportResult buildPayrollMonthly(int year, int month);

  /** Thống kê lương cả năm, cả ba cấp. */
  ReportResult buildPayrollYearly(int year);
}
