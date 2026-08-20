package vn.cty.chamcong.domain.services.impl;

import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import vn.cty.chamcong.domain.exceptions.AttendanceLockedException;
import vn.cty.chamcong.domain.repositories.EmployeeRepository;
import vn.cty.chamcong.domain.services.DailyCalculationService;
import vn.cty.chamcong.domain.services.TimesheetRecalculationService;

/**
 * Điều phối việc tính lại công theo lô.
 *
 * <p>Tách khỏi {@link DailyCalculationService} có lý do kỹ thuật cụ thể: nếu đặt vòng lặp ngay
 * trong lớp đó thì lời gọi {@code calculate()} là self-invocation, đi thẳng vào đối tượng thật
 * chứ không qua proxy của Spring, khiến {@code @Transactional} trên mỗi ngày mất tác dụng và cả
 * lô hàng nghìn ngày dùng chung một transaction khổng lồ. Gọi qua một bean khác thì mỗi ngày có
 * transaction riêng thật sự, và một ngày lỗi không kéo đổ cả lô.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TimesheetRecalculationServiceImpl implements TimesheetRecalculationService {

  private final DailyCalculationService dailyCalculationService;
  private final EmployeeRepository employeeRepository;

  /** Tính lại công cho một nhóm nhân viên trong một khoảng ngày. */
  @Override
  public Summary recalculate(List<Long> employeeIds, LocalDate from, LocalDate to) {
    if (from.isAfter(to)) {
      throw new IllegalArgumentException("Ngày bắt đầu phải nhỏ hơn hoặc bằng ngày kết thúc");
    }
    int calculated = 0;
    int lockedSkipped = 0;
    int failed = 0;

    for (Long employeeId : employeeIds) {
      for (LocalDate date = from; !date.isAfter(to); date = date.plusDays(1)) {
        try {
          dailyCalculationService.calculate(employeeId, date);
          calculated++;
        } catch (AttendanceLockedException e) {
          lockedSkipped++;
        } catch (RuntimeException e) {
          failed++;
          log.error("Lỗi tính công nhân viên {} ngày {}", employeeId, date, e);
        }
      }
    }

    log.info(
        "Tính lại công {} → {}: {} ngày thành công, {} ngày đã khoá, {} ngày lỗi",
        from, to, calculated, lockedSkipped, failed);
    return new Summary(calculated, lockedSkipped, failed);
  }

  /** Tính lại toàn bộ nhân viên đang làm việc trong một ngày. */
  @Override
  public Summary recalculateAllForDate(LocalDate workDate) {
    List<Long> ids = employeeRepository.findActiveIdsOn(workDate);
    log.info("Bắt đầu tính công ngày {} cho {} nhân viên", workDate, ids.size());
    return recalculate(ids, workDate, workDate);
  }

  /**
   * Tính lại N ngày gần nhất — dùng cho job chạy hằng đêm. Số ngày lấy từ {@code sys.config
   * attendance.recalc_days_back}.
   */
  @Override
  public Summary recalculateRecentDays(LocalDate today, int daysBack) {
    LocalDate from = today.minusDays(Math.max(0, daysBack - 1));
    List<Long> ids = employeeRepository.findActiveIdsOn(today);
    return recalculate(ids, from, today);
  }
}
