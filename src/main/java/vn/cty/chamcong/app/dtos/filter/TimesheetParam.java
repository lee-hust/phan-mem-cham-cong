package vn.cty.chamcong.app.dtos.filter;

import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;
import org.springframework.format.annotation.DateTimeFormat;

/** Tham số tra cứu bảng công theo ngày. */
@Getter
@Setter
public class TimesheetParam {

  private String keyword;
  private Long employeeId;

  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
  private LocalDate from;

  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
  private LocalDate to;

  private String sortField;
  private String sortOrder;
}
