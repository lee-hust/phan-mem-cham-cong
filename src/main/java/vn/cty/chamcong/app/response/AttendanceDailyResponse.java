package vn.cty.chamcong.app.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import vn.cty.chamcong.domain.entities.AttendanceDaily;

/** Công một ngày, dạng hiển thị cho màn hình bảng công cá nhân. */
@Data
@AllArgsConstructor
@NoArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class AttendanceDailyResponse {

  private Long id;
  private Long employeeId;
  private LocalDate workDate;
  private String dayType;
  private Long shiftId;
  private Instant expectedIn;
  private Instant expectedOut;
  private Instant firstCheckIn;
  private Instant lastCheckOut;
  private int workMinutes;
  private int lateMinutes;
  private int earlyLeaveMinutes;
  private int leaveMinutes;
  private int nightMinutes;
  private int otWeekdayMinutes;
  private int otWeeklyRestMinutes;
  private int otHolidayMinutes;
  private int otNightMinutes;
  private int otTotalMinutes;
  private BigDecimal workDayValue;
  private BigDecimal leaveDayValue;
  private String status;
  private boolean hasViolation;
  private boolean locked;
  private String note;

  public static AttendanceDailyResponse from(AttendanceDaily d) {
    return new AttendanceDailyResponse(
        d.getId(),
        d.getEmployeeId(),
        d.getWorkDate(),
        d.getDayType().name(),
        d.getShiftId(),
        d.getExpectedIn(),
        d.getExpectedOut(),
        d.getFirstCheckIn(),
        d.getLastCheckOut(),
        d.getWorkMinutes(),
        d.getLateMinutes(),
        d.getEarlyLeaveMinutes(),
        d.getLeaveMinutes(),
        d.getNightMinutes(),
        d.getOtWeekdayMinutes(),
        d.getOtWeeklyRestMinutes(),
        d.getOtHolidayMinutes(),
        d.getOtNightMinutes(),
        d.getOtTotalMinutes(),
        d.getWorkDayValue(),
        d.getLeaveDayValue(),
        d.getStatus().name(),
        d.isHasViolation(),
        d.isLocked(),
        d.getNote());
  }
}
