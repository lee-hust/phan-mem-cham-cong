package vn.cty.chamcong.domain.repositories;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;
import vn.cty.chamcong.domain.entities.JobExecution;
import vn.cty.chamcong.domain.enums.JobStatus;

@Repository
public interface JobExecutionRepository extends JpaRepository<JobExecution, Long>, JpaSpecificationExecutor<JobExecution> {

  Optional<JobExecution> findFirstByJobNameOrderByStartedAtDesc(String jobName);

  List<JobExecution> findByStatusAndStartedAtBefore(JobStatus status, OffsetDateTime before);

}
