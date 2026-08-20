package vn.cty.chamcong.app.dtos;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Yêu cầu chạy runner sinh dữ liệu mô phỏng.
 *
 * <p>Hoặc truyền {@code year} để dựng trọn một năm, hoặc truyền cặp {@code fromDate}/{@code toDate}
 * để sinh một khoảng hẹp. Truyền cả hai thì {@code year} được ưu tiên.
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class SimulationRunDto {

  @Min(value = 2000, message = "Năm phải từ 2000 trở lên")
  @Max(value = 2100, message = "Năm phải nhỏ hơn 2100")
  private Integer year;

  private LocalDate fromDate;

  private LocalDate toDate;

  @Min(value = 1, message = "Số nhân viên mục tiêu phải lớn hơn 0")
  @Max(value = 100000, message = "Số nhân viên mục tiêu tối đa 100.000")
  private Integer employeeTarget;

  /** Có tính công ngay sau khi sinh punch hay không. Tắt để sinh dữ liệu trước, tính sau. */
  private boolean calculateAfterGenerate = true;
}
