package vn.cty.chamcong.domain.services;

import java.time.LocalDate;
import java.util.List;

/** Điều phối việc tính lại công theo lô. */
public interface TimesheetRecalculationService {

  /** Kết quả một lần chạy tính lại. */
  record Summary(int calculated, int lockedSkipped, int failed) {

    public int total() {
      return calculated + lockedSkipped + failed;
    }
  }

  Summary recalculate(List<Long> employeeIds, LocalDate from, LocalDate to);

  Summary recalculateAllForDate(LocalDate workDate);

  Summary recalculateRecentDays(LocalDate today, int daysBack);
}
