package vn.cty.chamcong.domain.enums;

import java.time.LocalDate;

/** Chu kỳ tổng hợp của một dòng báo cáo. */
public enum ReportPeriodType {

  /** Một tháng dương lịch. {@code period_key} dạng {@code 2026-08}. */
  MONTH,

  /** Một năm dương lịch. {@code period_key} dạng {@code 2026}. */
  YEAR;

  /** Khoá chu kỳ chuẩn hoá, dùng làm một phần của ràng buộc duy nhất. */
  public String keyOf(int year, Integer month) {
    return this == MONTH ? "%04d-%02d".formatted(year, month) : "%04d".formatted(year);
  }

  public LocalDate fromDate(int year, Integer month) {
    return this == MONTH ? LocalDate.of(year, month, 1) : LocalDate.of(year, 1, 1);
  }

  public LocalDate toDate(int year, Integer month) {
    return this == MONTH
        ? LocalDate.of(year, month, 1).withDayOfMonth(LocalDate.of(year, month, 1).lengthOfMonth())
        : LocalDate.of(year, 12, 31);
  }
}
