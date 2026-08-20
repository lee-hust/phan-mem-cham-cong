package vn.cty.chamcong.app.controllers;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import vn.cty.chamcong.app.dtos.RecalculateDto;
import vn.cty.chamcong.app.response.AttendanceDailyResponse;
import vn.cty.chamcong.config.security.SecurityUtils;
import vn.cty.chamcong.domain.enums.DataScope;
import vn.cty.chamcong.domain.exceptions.ErrorMessageOm;
import vn.cty.chamcong.domain.exceptions.ExceptionOm;
import vn.cty.chamcong.domain.repositories.AttendanceDailyRepository;
import vn.cty.chamcong.domain.repositories.EmployeeRepository;
import vn.cty.chamcong.domain.services.TimesheetRecalculationService;

/** Tra cứu và tính lại bảng công theo ngày. */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/timesheet")
@Tag(name = "Bảng công", description = "Tra cứu công theo ngày và tính lại công")
public class TimesheetController {

  private final AttendanceDailyRepository attendanceDailyRepository;
  private final TimesheetRecalculationService timesheetRecalculationService;
  private final EmployeeRepository employeeRepository;

  @GetMapping("/daily")
  @PreAuthorize("hasAuthority('timesheet:view')")
  @Operation(summary = "Công theo ngày của một nhân viên trong khoảng thời gian")
  public List<AttendanceDailyResponse> getDailyTimesheets(
      @RequestParam Long employeeId,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {

    assertCanRead(employeeId);
    return attendanceDailyRepository
        .findByEmployeeIdAndWorkDateBetweenOrderByWorkDateAsc(employeeId, from, to)
        .stream()
        .map(AttendanceDailyResponse::from)
        .toList();
  }

  @GetMapping("/daily/me")
  @Operation(summary = "Công theo ngày của chính bạn")
  public List<AttendanceDailyResponse> getMyDailyTimesheets(
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {

    Long employeeId =
        SecurityUtils.currentEmployeeId()
            .orElseThrow(
                () ->
                    new ExceptionOm(
                        ErrorMessageOm.NOT_FOUND,
                        "Tài khoản của bạn chưa được gắn với hồ sơ nhân viên"));

    return attendanceDailyRepository
        .findByEmployeeIdAndWorkDateBetweenOrderByWorkDateAsc(employeeId, from, to)
        .stream()
        .map(AttendanceDailyResponse::from)
        .toList();
  }

  @GetMapping("/violations")
  @PreAuthorize("hasAuthority('timesheet:view')")
  @Operation(summary = "Danh sách ngày công có vi phạm để nhắc nhân viên giải trình")
  public List<AttendanceDailyResponse> getViolations(
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {

    return attendanceDailyRepository.findViolations(from, to).stream()
        .map(AttendanceDailyResponse::from)
        .toList();
  }

  @PostMapping("/_recalculate")
  @PreAuthorize("hasAuthority('timesheet:calculate')")
  @Operation(summary = "Tính lại công; ngày thuộc kỳ đã chốt sẽ được bỏ qua")
  public TimesheetRecalculationService.Summary recalculateTimesheets(
      @RequestBody @Valid RecalculateDto recalculateDto) {

    List<Long> ids =
        (recalculateDto.getEmployeeIds() == null || recalculateDto.getEmployeeIds().isEmpty())
            ? employeeRepository.findActiveIdsOn(recalculateDto.getTo())
            : recalculateDto.getEmployeeIds();

    return timesheetRecalculationService.recalculate(
        ids, recalculateDto.getFrom(), recalculateDto.getTo());
  }

  /** Người dùng phạm vi SELF chỉ được xem công của chính mình. */
  private void assertCanRead(Long employeeId) {
    var principal = SecurityUtils.requirePrincipal();
    if (principal.getDataScope() == DataScope.SELF
        && !employeeId.equals(principal.getEmployeeId())) {
      throw new ExceptionOm(ErrorMessageOm.OUT_OF_DATA_SCOPE);
    }
  }
}
