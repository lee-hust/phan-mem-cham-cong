package vn.cty.chamcong.app.dtos.filter;

import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.Setter;
import org.springframework.format.annotation.DateTimeFormat;
import vn.cty.chamcong.domain.enums.JobStatus;

/** Tham số tra cứu nhật ký chạy job. */
@Getter
@Setter
public class JobExecutionParam {

  private String keyword;

  private String jobName;

  private JobStatus status;

  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
  private OffsetDateTime from;

  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
  private OffsetDateTime to;

  private String sortField;

  private String sortOrder;
}
