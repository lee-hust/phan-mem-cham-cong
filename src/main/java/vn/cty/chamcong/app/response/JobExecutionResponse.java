package vn.cty.chamcong.app.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.OffsetDateTime;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import vn.cty.chamcong.domain.entities.JobExecution;

/** Một dòng nhật ký chạy job. */
@Data
@AllArgsConstructor
@NoArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class JobExecutionResponse {

  private Long id;
  private String jobName;
  private String jobParams;
  private String status;
  private OffsetDateTime startedAt;
  private OffsetDateTime finishedAt;
  private Long durationMillis;
  private Integer processedCount;
  private Integer errorCount;
  private String message;

  public static JobExecutionResponse from(JobExecution j) {
    JobExecutionResponse res = new JobExecutionResponse();
    res.setId(j.getId());
    res.setJobName(j.getJobName());
    res.setJobParams(j.getJobParams());
    res.setStatus(j.getStatus().name());
    res.setStartedAt(j.getStartedAt());
    res.setFinishedAt(j.getFinishedAt());
    res.setDurationMillis(j.duration() == null ? null : j.duration().toMillis());
    res.setProcessedCount(j.getProcessedCount());
    res.setErrorCount(j.getErrorCount());
    res.setMessage(j.getMessage());
    return res;
  }
}
