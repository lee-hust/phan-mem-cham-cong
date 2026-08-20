package vn.cty.chamcong.domain.services;

import java.time.LocalDate;

/**
 * Runner sinh dữ liệu chấm công mô phỏng cho môi trường thử nghiệm và đo tải.
 *
 * <p>Sinh ra bộ dữ liệu đủ giống thật để chạy được toàn bộ chuỗi nghiệp vụ: phân ca cả năm,
 * punch vào/ra có đi muộn, về sớm, quên chấm, nghỉ phép, tăng ca, ca đêm. Không có bộ dữ liệu
 * này thì không thể biết engine tính công và các báo cáo chịu được 2.000 nhân viên hay không.
 *
 * <p><b>Chỉ dùng cho môi trường thử nghiệm.</b> Mọi phương thức ở đây ghi hàng trăm nghìn bản
 * ghi và được chặn bằng cờ {@code app.simulation.enabled}, mặc định TẮT.
 */
public interface SimulationService {

  /** Số bản ghi đã sinh trong một lần chạy. */
  record SimulationSummary(
      int employeesCreated,
      int rostersCreated,
      int punchesCreated,
      int leaveRequestsCreated,
      int daysProcessed,
      LocalDate fromDate,
      LocalDate toDate) {

    public static SimulationSummary empty(LocalDate from, LocalDate to) {
      return new SimulationSummary(0, 0, 0, 0, 0, from, to);
    }

    public SimulationSummary plus(SimulationSummary other) {
      return new SimulationSummary(
          employeesCreated + other.employeesCreated,
          rostersCreated + other.rostersCreated,
          punchesCreated + other.punchesCreated,
          leaveRequestsCreated + other.leaveRequestsCreated,
          daysProcessed + other.daysProcessed,
          fromDate,
          other.toDate);
    }

    public int totalRows() {
      return employeesCreated + rostersCreated + punchesCreated + leaveRequestsCreated;
    }
  }

  /**
   * Bảo đảm có đủ {@code target} nhân viên đang làm việc, tạo bù phần còn thiếu kèm hợp đồng
   * lao động. Gọi lại nhiều lần không sinh trùng.
   */
  SimulationSummary seedEmployees(int target);

  /** Sinh phân ca và punch cho đúng một ngày. Chạy lại cùng một ngày cho ra cùng dữ liệu. */
  SimulationSummary generateDay(LocalDate workDate);

  /** Sinh phân ca và punch cho một khoảng ngày, xử lý tuần tự từng ngày để giới hạn bộ nhớ. */
  SimulationSummary generateRange(LocalDate fromDate, LocalDate toDate);

  /**
   * Dựng trọn bộ dữ liệu một năm: tạo đủ nhân viên rồi sinh dữ liệu cho từng ngày trong năm.
   *
   * @param year năm dương lịch cần sinh
   */
  SimulationSummary generateFullYear(int year);
}
