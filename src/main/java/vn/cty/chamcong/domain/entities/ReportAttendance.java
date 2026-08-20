package vn.cty.chamcong.domain.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import vn.cty.chamcong.domain.enums.ReportPeriodType;
import vn.cty.chamcong.domain.enums.ReportScopeType;

/**
 * Một dòng thống kê chuyên cần đã tổng hợp sẵn.
 *
 * <p>Cùng một bảng phục vụ cả ba cấp (nhân viên / phòng ban / công ty) và cả hai chu kỳ
 * (tháng / năm), phân biệt bằng bộ bốn {@code scopeType, scopeId, periodType, periodKey} —
 * cũng chính là ràng buộc duy nhất, nên job chạy lại bao nhiêu lần cũng cho cùng kết quả.
 */
@Entity
@Table(name = "report_attendance", schema = "att")
@Getter
@Setter
@NoArgsConstructor
public class ReportAttendance {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "id")
  private Long id;

  @Column(name = "company_id", nullable = false)
  private Long companyId;

  @Enumerated(EnumType.STRING)
  @Column(name = "scope_type", nullable = false, length = 15)
  private ReportScopeType scopeType;

  @Column(name = "scope_id", nullable = false)
  private Long scopeId = 0L;

  @Column(name = "scope_code", length = 50)
  private String scopeCode;

  @Column(name = "scope_name", length = 255)
  private String scopeName;

  @Column(name = "department_id")
  private Long departmentId;

  @Enumerated(EnumType.STRING)
  @Column(name = "period_type", nullable = false, length = 10)
  private ReportPeriodType periodType;

  @Column(name = "period_key", nullable = false, length = 7)
  private String periodKey;

  @Column(name = "period_year", nullable = false)
  private Short periodYear;

  @Column(name = "period_month")
  private Short periodMonth;

  @Column(name = "from_date", nullable = false)
  private LocalDate fromDate;

  @Column(name = "to_date", nullable = false)
  private LocalDate toDate;

  @Column(name = "employee_count", nullable = false)
  private Integer employeeCount = 0;

  @Column(name = "calendar_days", nullable = false)
  private Integer calendarDays = 0;

  @Column(name = "scheduled_days", nullable = false)
  private BigDecimal scheduledDays = BigDecimal.ZERO;

  @Column(name = "actual_work_days", nullable = false)
  private BigDecimal actualWorkDays = BigDecimal.ZERO;

  @Column(name = "absent_days", nullable = false)
  private BigDecimal absentDays = BigDecimal.ZERO;

  @Column(name = "leave_paid_days", nullable = false)
  private BigDecimal leavePaidDays = BigDecimal.ZERO;

  @Column(name = "leave_unpaid_days", nullable = false)
  private BigDecimal leaveUnpaidDays = BigDecimal.ZERO;

  @Column(name = "holiday_days", nullable = false)
  private BigDecimal holidayDays = BigDecimal.ZERO;

  @Column(name = "weekly_rest_days", nullable = false)
  private BigDecimal weeklyRestDays = BigDecimal.ZERO;

  @Column(name = "work_minutes", nullable = false)
  private Long workMinutes = 0L;

  @Column(name = "paid_minutes", nullable = false)
  private Long paidMinutes = 0L;

  @Column(name = "night_minutes", nullable = false)
  private Long nightMinutes = 0L;

  @Column(name = "late_count", nullable = false)
  private Integer lateCount = 0;

  @Column(name = "late_minutes", nullable = false)
  private Long lateMinutes = 0L;

  @Column(name = "early_leave_count", nullable = false)
  private Integer earlyLeaveCount = 0;

  @Column(name = "early_leave_minutes", nullable = false)
  private Long earlyLeaveMinutes = 0L;

  @Column(name = "missing_punch_count", nullable = false)
  private Integer missingPunchCount = 0;

  @Column(name = "absent_count", nullable = false)
  private Integer absentCount = 0;

  @Column(name = "violation_count", nullable = false)
  private Integer violationCount = 0;

  @Column(name = "ot_weekday_minutes", nullable = false)
  private Long otWeekdayMinutes = 0L;

  @Column(name = "ot_weekly_rest_minutes", nullable = false)
  private Long otWeeklyRestMinutes = 0L;

  @Column(name = "ot_holiday_minutes", nullable = false)
  private Long otHolidayMinutes = 0L;

  @Column(name = "ot_night_minutes", nullable = false)
  private Long otNightMinutes = 0L;

  @Column(name = "ot_total_minutes", nullable = false)
  private Long otTotalMinutes = 0L;

  @Column(name = "attendance_rate", nullable = false)
  private BigDecimal attendanceRate = BigDecimal.ZERO;

  @Column(name = "late_rate", nullable = false)
  private BigDecimal lateRate = BigDecimal.ZERO;

  @Column(name = "absence_rate", nullable = false)
  private BigDecimal absenceRate = BigDecimal.ZERO;

  @Column(name = "avg_late_minutes", nullable = false)
  private BigDecimal avgLateMinutes = BigDecimal.ZERO;

  @Column(name = "source_row_count", nullable = false)
  private Integer sourceRowCount = 0;

  @Column(name = "calculated_at", nullable = false)
  private OffsetDateTime calculatedAt;
}
