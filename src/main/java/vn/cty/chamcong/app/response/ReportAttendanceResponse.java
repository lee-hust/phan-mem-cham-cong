package vn.cty.chamcong.app.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import vn.cty.chamcong.domain.entities.ReportAttendance;

/** Một dòng thống kê chuyên cần trả ra cho client. */
@Data
@AllArgsConstructor
@NoArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ReportAttendanceResponse {

  private Long id;
  private String scopeType;
  private Long scopeId;
  private String scopeCode;
  private String scopeName;
  private Long departmentId;
  private String periodType;
  private String periodKey;
  private LocalDate fromDate;
  private LocalDate toDate;

  private Integer employeeCount;
  private BigDecimal scheduledDays;
  private BigDecimal actualWorkDays;
  private BigDecimal absentDays;
  private BigDecimal leavePaidDays;
  private BigDecimal leaveUnpaidDays;
  private BigDecimal holidayDays;

  private Long workMinutes;
  private Long nightMinutes;

  private Integer lateCount;
  private Long lateMinutes;
  private Integer earlyLeaveCount;
  private Long earlyLeaveMinutes;
  private Integer missingPunchCount;
  private Integer violationCount;

  private Long otTotalMinutes;
  private Long otWeekdayMinutes;
  private Long otWeeklyRestMinutes;
  private Long otHolidayMinutes;
  private Long otNightMinutes;

  private BigDecimal attendanceRate;
  private BigDecimal lateRate;
  private BigDecimal absenceRate;
  private BigDecimal avgLateMinutes;

  private OffsetDateTime calculatedAt;

  public static ReportAttendanceResponse from(ReportAttendance r) {
    ReportAttendanceResponse res = new ReportAttendanceResponse();
    res.setId(r.getId());
    res.setScopeType(r.getScopeType().name());
    res.setScopeId(r.getScopeId());
    res.setScopeCode(r.getScopeCode());
    res.setScopeName(r.getScopeName());
    res.setDepartmentId(r.getDepartmentId());
    res.setPeriodType(r.getPeriodType().name());
    res.setPeriodKey(r.getPeriodKey());
    res.setFromDate(r.getFromDate());
    res.setToDate(r.getToDate());
    res.setEmployeeCount(r.getEmployeeCount());
    res.setScheduledDays(r.getScheduledDays());
    res.setActualWorkDays(r.getActualWorkDays());
    res.setAbsentDays(r.getAbsentDays());
    res.setLeavePaidDays(r.getLeavePaidDays());
    res.setLeaveUnpaidDays(r.getLeaveUnpaidDays());
    res.setHolidayDays(r.getHolidayDays());
    res.setWorkMinutes(r.getWorkMinutes());
    res.setNightMinutes(r.getNightMinutes());
    res.setLateCount(r.getLateCount());
    res.setLateMinutes(r.getLateMinutes());
    res.setEarlyLeaveCount(r.getEarlyLeaveCount());
    res.setEarlyLeaveMinutes(r.getEarlyLeaveMinutes());
    res.setMissingPunchCount(r.getMissingPunchCount());
    res.setViolationCount(r.getViolationCount());
    res.setOtTotalMinutes(r.getOtTotalMinutes());
    res.setOtWeekdayMinutes(r.getOtWeekdayMinutes());
    res.setOtWeeklyRestMinutes(r.getOtWeeklyRestMinutes());
    res.setOtHolidayMinutes(r.getOtHolidayMinutes());
    res.setOtNightMinutes(r.getOtNightMinutes());
    res.setAttendanceRate(r.getAttendanceRate());
    res.setLateRate(r.getLateRate());
    res.setAbsenceRate(r.getAbsenceRate());
    res.setAvgLateMinutes(r.getAvgLateMinutes());
    res.setCalculatedAt(r.getCalculatedAt());
    return res;
  }
}
