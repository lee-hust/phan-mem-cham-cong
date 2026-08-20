package vn.cty.chamcong.app.dtos;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Yêu cầu tính lại công. Bỏ trống {@code employeeIds} để tính cho toàn bộ nhân viên. */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class RecalculateDto {

  private List<Long> employeeIds;

  @NotNull(message = "Ngày bắt đầu không được để trống")
  private LocalDate from;

  @NotNull(message = "Ngày kết thúc không được để trống")
  private LocalDate to;
}
