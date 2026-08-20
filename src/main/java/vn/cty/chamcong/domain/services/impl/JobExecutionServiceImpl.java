package vn.cty.chamcong.domain.services.impl;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.function.Function;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import vn.cty.chamcong.domain.entities.JobExecution;
import vn.cty.chamcong.domain.enums.JobStatus;
import vn.cty.chamcong.domain.repositories.JobExecutionRepository;
import vn.cty.chamcong.domain.services.JobExecutionService;

/**
 * Ghi nhật ký vòng đời job.
 *
 * <p>Bản ghi mở và bản ghi đóng phải nằm trong transaction RIÊNG so với thân job. Dùng chung
 * thì khi job lỗi và rollback, nhật ký cũng biến mất — đúng lúc cần đọc nhất lại không còn gì.
 *
 * <p>Dùng {@link TransactionTemplate} chứ không phải {@code @Transactional(REQUIRES_NEW)} trên
 * method private/protected: gọi {@code this.open(...)} là self-invocation, đi thẳng vào đối
 * tượng thật chứ không qua proxy Spring, nên annotation mất tác dụng hoàn toàn và ta lại rơi
 * đúng vào cái bẫy vừa muốn tránh.
 */
@Slf4j
@Service
public class JobExecutionServiceImpl implements JobExecutionService {

  private static final int MESSAGE_MAX_LENGTH = 4000;

  private final JobExecutionRepository jobExecutionRepository;
  private final TransactionTemplate newTransaction;

  public JobExecutionServiceImpl(
      JobExecutionRepository jobExecutionRepository, PlatformTransactionManager transactionManager) {
    this.jobExecutionRepository = jobExecutionRepository;
    this.newTransaction = new TransactionTemplate(transactionManager);
    this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
  }

  @Override
  public JobExecution run(String jobName, String params, Function<JobExecution, JobOutcome> body) {
    JobExecution execution = open(jobName, params);
    long startNanos = System.nanoTime();

    try {
      JobOutcome outcome = body.apply(execution);
      JobStatus status = outcome.errors() > 0 ? JobStatus.PARTIAL : JobStatus.SUCCESS;
      JobExecution closed =
          close(execution.getId(), status, outcome.processed(), outcome.errors(), outcome.message());
      log.info(
          "Job {} kết thúc {} — {} bản ghi, {} lỗi, {} ms",
          jobName,
          status,
          outcome.processed(),
          outcome.errors(),
          (System.nanoTime() - startNanos) / 1_000_000);
      return closed;

    } catch (RuntimeException e) {
      log.error(
          "Job {} thất bại sau {} ms", jobName, (System.nanoTime() - startNanos) / 1_000_000, e);
      close(execution.getId(), JobStatus.FAILED, 0, 1, describe(e));
      throw e;
    }
  }

  @Override
  @Transactional
  public int markStaleAsFailed(int olderThanMinutes) {
    OffsetDateTime threshold = OffsetDateTime.now().minusMinutes(olderThanMinutes);
    List<JobExecution> stale =
        jobExecutionRepository.findByStatusAndStartedAtBefore(JobStatus.RUNNING, threshold);

    for (JobExecution execution : stale) {
      execution.setStatus(JobStatus.FAILED);
      execution.setFinishedAt(OffsetDateTime.now());
      execution.setErrorCount(1);
      execution.setMessage(
          "Bản ghi treo ở trạng thái RUNNING quá %d phút — nhiều khả năng ứng dụng dừng giữa chừng."
              .formatted(olderThanMinutes));
    }
    if (!stale.isEmpty()) {
      jobExecutionRepository.saveAll(stale);
      log.warn("Đã đánh dấu {} bản ghi job treo thành FAILED", stale.size());
    }
    return stale.size();
  }

  private JobExecution open(String jobName, String params) {
    return newTransaction.execute(
        status -> {
          JobExecution execution = new JobExecution();
          execution.setJobName(jobName);
          execution.setJobParams(params);
          execution.setStatus(JobStatus.RUNNING);
          execution.setStartedAt(OffsetDateTime.now());
          return jobExecutionRepository.save(execution);
        });
  }

  private JobExecution close(
      Long id, JobStatus jobStatus, int processed, int errors, String message) {
    return newTransaction.execute(
        status -> {
          JobExecution execution = jobExecutionRepository.findById(id).orElseThrow();
          execution.setStatus(jobStatus);
          execution.setFinishedAt(OffsetDateTime.now());
          execution.setProcessedCount(processed);
          execution.setErrorCount(errors);
          execution.setMessage(truncate(message));
          return jobExecutionRepository.save(execution);
        });
  }

  private String describe(RuntimeException e) {
    return "%s: %s".formatted(e.getClass().getSimpleName(), e.getMessage());
  }

  private String truncate(String message) {
    if (message == null || message.length() <= MESSAGE_MAX_LENGTH) {
      return message;
    }
    return message.substring(0, MESSAGE_MAX_LENGTH - 3) + "...";
  }
}
