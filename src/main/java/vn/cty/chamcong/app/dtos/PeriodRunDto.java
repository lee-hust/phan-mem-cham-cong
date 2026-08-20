package vn.cty.chamcong.app.dtos;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Yêu cầu chạy một kỳ: chốt bảng công, tính lương, hoặc dựng báo cáo. */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class PeriodRunDto {

  @NotNull(message = "Năm không được để trống")
  @Min(value = 2000, message = "Năm phải từ 2000 trở lên")
  @Max(value = 2100, message = "Năm phải nhỏ hơn 2100")
  private Integer year;

  /** Bỏ trống khi chạy theo chu kỳ năm. */
  @Min(value = 1, message = "Tháng phải từ 1 đến 12")
  @Max(value = 12, message = "Tháng phải từ 1 đến 12")
  private Integer month;

  /**
   * Số ngày công chuẩn dùng chia lương tháng. Bỏ trống để lấy số ngày làm việc thực tế
   * (trừ thứ Bảy và Chủ nhật) của tháng đó.
   */
  private BigDecimal standardWorkDays;
}
