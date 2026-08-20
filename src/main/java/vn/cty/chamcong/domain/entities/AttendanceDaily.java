package vn.cty.chamcong.domain.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import vn.cty.chamcong.domain.enums.AttendanceStatus;
import vn.cty.chamcong.domain.enums.DayType;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * Kết quả tính công một nhân viên trong một ngày.
 *
 * <p>Bảng này là dữ liệu dẫn xuất: có thể xoá và dựng lại hoàn toàn từ
 * {@code raw_punch + roster + holiday + đơn từ đã duyệt}. Ngoại lệ duy nhất là khi
 * {@code locked = true} — lúc đó bản ghi trở thành bất biến.
 */
@Entity
@Table(name = "attendance_daily", schema = "att",
        uniqueConstraints = @UniqueConstraint(columnNames = {"employee_id", "work_date"}))
@Getter
@Setter
@NoArgsConstructor
public class AttendanceDaily {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "company_id", nullable = false)
    private Long companyId;

    @Column(name = "employee_id", nullable = false)
    private Long employeeId;

    @Column(name = "work_date", nullable = false)
    private LocalDate workDate;

    @Column(name = "department_id")
    private Long departmentId;

    @Column(name = "shift_id")
    private Long shiftId;

    @Enumerated(EnumType.STRING)
    @Column(name = "day_type", nullable = false, length = 20)
    private DayType dayType = DayType.WORKING;

    @Column(name = "expected_in")
    private Instant expectedIn;

    @Column(name = "expected_out")
    private Instant expectedOut;

    @Column(name = "first_check_in")
    private Instant firstCheckIn;

    @Column(name = "last_check_out")
    private Instant lastCheckOut;

    @Column(name = "punch_count", nullable = false)
    private short punchCount;

    @Column(name = "work_minutes", nullable = false)
    private int workMinutes;

    @Column(name = "paid_minutes", nullable = false)
    private int paidMinutes;

    @Column(name = "break_minutes", nullable = false)
    private int breakMinutes;

    @Column(name = "late_minutes", nullable = false)
    private int lateMinutes;

    @Column(name = "early_leave_minutes", nullable = false)
    private int earlyLeaveMinutes;

    @Column(name = "absent_minutes", nullable = false)
    private int absentMinutes;

    @Column(name = "leave_minutes", nullable = false)
    private int leaveMinutes;

    @Column(name = "night_minutes", nullable = false)
    private int nightMinutes;

    @Column(name = "ot_weekday_minutes", nullable = false)
    private int otWeekdayMinutes;

    @Column(name = "ot_weekly_rest_minutes", nullable = false)
    private int otWeeklyRestMinutes;

    @Column(name = "ot_holiday_minutes", nullable = false)
    private int otHolidayMinutes;

    @Column(name = "ot_night_minutes", nullable = false)
    private int otNightMinutes;

    @Column(name = "ot_total_minutes", nullable = false)
    private int otTotalMinutes;

    @Column(name = "work_day_value", nullable = false, precision = 4, scale = 2)
    private BigDecimal workDayValue = BigDecimal.ZERO;

    @Column(name = "leave_day_value", nullable = false, precision = 4, scale = 2)
    private BigDecimal leaveDayValue = BigDecimal.ZERO;

    @Column(name = "leave_type_id")
    private Long leaveTypeId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 25)
    private AttendanceStatus status = AttendanceStatus.NOT_CALCULATED;

    @Column(name = "has_violation", nullable = false)
    private boolean hasViolation;

    @Column(name = "applied_adjustment_id")
    private Long appliedAdjustmentId;

    @Column(name = "applied_overtime_id")
    private Long appliedOvertimeId;

    @Column(name = "applied_leave_id")
    private Long appliedLeaveId;

    @Column(name = "is_locked", nullable = false)
    private boolean locked;

    @Column(name = "calc_version", nullable = false)
    private int calcVersion = 1;

    @Column(name = "calculated_at")
    private OffsetDateTime calculatedAt;

    @Column(length = 500)
    private String note;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt = OffsetDateTime.now();

    @Version
    @Column(nullable = false)
    private Long version = 0L;
}
