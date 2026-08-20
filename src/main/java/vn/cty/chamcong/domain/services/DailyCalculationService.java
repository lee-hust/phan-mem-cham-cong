package vn.cty.chamcong.domain.services;

import java.time.LocalDate;
import vn.cty.chamcong.domain.entities.AttendanceDaily;

/** Nối engine tính công thuần với database, tính một nhân viên trong một ngày. */
public interface DailyCalculationService {

  /**
   * Tính lại công một nhân viên trong một ngày và ghi đè kết quả cũ.
   *
   * @throws vn.cty.chamcong.domain.exceptions.AttendanceLockedException nếu ngày đó thuộc kỳ
   *     công đã chốt
   */
  AttendanceDaily calculate(Long employeeId, LocalDate workDate);
}
