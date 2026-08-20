package vn.cty.chamcong.app.controllers;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import vn.cty.chamcong.app.dtos.SimulationRunDto;
import vn.cty.chamcong.app.response.MessageResponse;
import vn.cty.chamcong.domain.exceptions.ErrorMessageOm;
import vn.cty.chamcong.domain.exceptions.ExceptionOm;
import vn.cty.chamcong.domain.services.BulkAttendanceCalculationService;
import vn.cty.chamcong.domain.services.JobExecutionService;
import vn.cty.chamcong.domain.services.SimulationService;

/**
 * Điều khiển runner sinh dữ liệu mô phỏng.
 *
 * <p>Chỉ dành cho môi trường thử nghiệm; mọi endpoint đều đòi quyền {@code config:manage} và
 * bị chặn thêm một lớp nữa bởi cờ {@code app.simulation.enabled} ở tầng service.
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/simulation")
@Tag(name = "Mô phỏng", description = "Sinh dữ liệu chấm công cho môi trường thử nghiệm")
public class SimulationController {

  private final SimulationService simulationService;
  private final BulkAttendanceCalculationService bulkCalculationService;
  private final JobExecutionService jobExecutionService;
  private final ThreadPoolTaskScheduler taskScheduler;

  @PostMapping("/_seed-employees")
  @PreAuthorize("hasAuthority('config:manage')")
  @Operation(summary = "Tạo bù nhân viên mô phỏng cho đủ số lượng mục tiêu")
  public MessageResponse seedEmployees(@RequestParam(defaultValue = "2000") int target) {
    var execution =
        jobExecutionService.run(
            "SimulationSeedEmployeesJob",
            "{\"target\":%d}".formatted(target),
            job -> {
              var summary = simulationService.seedEmployees(target);
              return JobExecutionService.JobOutcome.of(
                  summary.employeesCreated(),
                  "Đã tạo %d nhân viên mới (mục tiêu %d)"
                      .formatted(summary.employeesCreated(), target));
            });
    return MessageResponse.builder().message(execution.getMessage()).build();
  }

  /**
   * Sinh dữ liệu cho một khoảng ngày và chờ kết quả.
   *
   * <p>Chạy đồng bộ nên chỉ dùng cho khoảng ngắn (vài ngày đến vài tuần). Muốn dựng cả năm thì
   * gọi {@code /_run-year} để chạy nền, tránh request treo tới lúc hết thời gian chờ.
   */
  @PostMapping("/_run")
  @PreAuthorize("hasAuthority('config:manage')")
  @Operation(summary = "Sinh dữ liệu cho một khoảng ngày, chạy đồng bộ")
  public SimulationService.SimulationSummary runRange(@RequestBody @Valid SimulationRunDto dto) {
    if (dto.getFromDate() == null || dto.getToDate() == null) {
      throw new ExceptionOm(ErrorMessageOm.VALIDATION_FAILED, "Phải truyền cả fromDate và toDate");
    }

    // Giữ kết quả ra ngoài lambda để vừa ghi được nhật ký vừa trả về cho client.
    // Mọi lần chạy đều phải để lại dấu vết trong sys.job_execution — chạy tay hay theo lịch
    // đều vậy, nếu không thì khi "không thấy dữ liệu đâu" sẽ chẳng biết bắt đầu tìm từ đâu.
    SimulationService.SimulationSummary[] holder = new SimulationService.SimulationSummary[1];

    // employeeTarget để trần (không nháy) nên phải bảo đảm nó luôn là số hoặc literal null.
    // PostgreSQL kiểm tra cú pháp khi ghi cột jsonb, chuỗi hỏng sẽ làm job chết ngay khi mở
    // bản ghi nhật ký — đúng lúc cần nhật ký nhất thì lại không có.
    String targetJson =
        dto.getEmployeeTarget() == null ? "null" : String.valueOf(dto.getEmployeeTarget());

    jobExecutionService.run(
        "SimulationRunRangeJob",
        "{\"from\":\"%s\",\"to\":\"%s\",\"employeeTarget\":%s}"
            .formatted(dto.getFromDate(), dto.getToDate(), targetJson),
        job -> {
          int created = 0;
          if (dto.getEmployeeTarget() != null) {
            created = simulationService.seedEmployees(dto.getEmployeeTarget()).employeesCreated();
          }
          var summary = simulationService.generateRange(dto.getFromDate(), dto.getToDate());
          holder[0] = summary;

          int calculated = 0;
          int failed = 0;
          if (dto.isCalculateAfterGenerate()) {
            var calc =
                bulkCalculationService.calculateRange(dto.getFromDate(), dto.getToDate());
            calculated = calc.calculated();
            failed = calc.failed();
          }
          return JobExecutionService.JobOutcome.of(
              summary.totalRows() + calculated,
              failed,
              "Tạo %d nhân viên, %d phân ca, %d punch, %d đơn nghỉ; tính công %d ngày"
                  .formatted(created, summary.rostersCreated(), summary.punchesCreated(),
                      summary.leaveRequestsCreated(), calculated));
        });

    return holder[0];
  }

  /**
   * Dựng trọn một năm dữ liệu, chạy nền.
   *
   * <p>Với 2.000 nhân viên đây là khoảng 730.000 phân ca và gần 2 triệu punch — mất nhiều phút.
   * Trả về ngay 202 và theo dõi tiến độ qua {@code GET /api/v1/job}.
   */
  @PostMapping("/_run-year")
  @ResponseStatus(HttpStatus.ACCEPTED)
  @PreAuthorize("hasAuthority('config:manage')")
  @Operation(summary = "Dựng trọn một năm dữ liệu, chạy nền và trả về ngay")
  public MessageResponse runYear(@RequestBody @Valid SimulationRunDto dto) {
    if (dto.getYear() == null) {
      throw new ExceptionOm(ErrorMessageOm.VALIDATION_FAILED, "Phải truyền year");
    }
    int year = dto.getYear();
    int target = dto.getEmployeeTarget() == null ? 2000 : dto.getEmployeeTarget();
    boolean calculate = dto.isCalculateAfterGenerate();

    taskScheduler.execute(
        () ->
            jobExecutionService.run(
                "SimulationFullYearJob",
                "{\"year\":%d,\"employeeTarget\":%d}".formatted(year, target),
                execution -> {
                  simulationService.seedEmployees(target);
                  var summary = simulationService.generateRange(
                      LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31));
                  int calculated = 0;
                  if (calculate) {
                    calculated = bulkCalculationService
                        .calculateRange(LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31))
                        .calculated();
                  }
                  return JobExecutionService.JobOutcome.of(
                      summary.totalRows() + calculated,
                      "Năm %d: %d phân ca, %d punch, %d ngày công đã tính"
                          .formatted(year, summary.rostersCreated(), summary.punchesCreated(),
                              calculated));
                }));

    return MessageResponse.builder()
        .message(("Đã khởi động dựng dữ liệu năm %d cho %d nhân viên. "
                + "Theo dõi tiến độ tại GET /api/v1/job?jobName=SimulationFullYearJob")
                .formatted(year, target))
        .build();
  }
}
