package vn.cty.chamcong.domain.services;

/**
 * Tính lương một kỳ và sinh phiếu lương cho từng nhân viên.
 *
 * <p>Thực hiện đúng mười bước theo thứ tự bắt buộc trong CLAUDE.md mục 8.1. Thứ tự này không
 * được đảo: bảo hiểm tính trên lương hợp đồng chứ không trên thu nhập thực nhận, còn thuế lại
 * tính sau khi đã trừ bảo hiểm — đảo hai bước là sai cả hai con số.
 */
public interface PayrollCalculationService {

  /** Kết quả một lần tính lương. */
  record PayrollResult(
      Long payrollPeriodId,
      String periodCode,
      int payslipCount,
      int skippedCount,
      java.math.BigDecimal totalGross,
      java.math.BigDecimal totalNet) {}

  /**
   * Tính lương cho một tháng. Yêu cầu kỳ công tương ứng đã được tổng hợp
   * ({@code att.timesheet_summary} có dữ liệu), nếu không sẽ không có gì để tính.
   *
   * @param standardWorkDays số ngày công chuẩn dùng chia lương tháng; truyền {@code null} để
   *     lấy số ngày làm việc thực tế của tháng
   */
  PayrollResult calculatePeriod(int year, int month, java.math.BigDecimal standardWorkDays);
}
