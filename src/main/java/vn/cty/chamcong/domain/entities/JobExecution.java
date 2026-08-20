package vn.cty.chamcong.domain.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import vn.cty.chamcong.domain.enums.JobStatus;

/**
 * Nhật ký một lần chạy job theo lịch.
 *
 * <p>Mọi job bắt buộc ghi vào đây — thiết kế trong docs/01 mục 7. Không có bảng này thì khi
 * job đêm chạy sai, sáng hôm sau không ai biết nó đã chạy hay chưa, xử lý bao nhiêu bản ghi.
 */
@Entity
@Table(name = "job_execution", schema = "sys")
@Getter
@Setter
@NoArgsConstructor
public class JobExecution {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "id")
  private Long id;

  @Column(name = "job_name", nullable = false, length = 100)
  private String jobName;

  /**
   * Tham số đầu vào của lần chạy, lưu dưới dạng JSON.
   *
   * <p>{@code @JdbcTypeCode(SqlTypes.JSON)} là bắt buộc, không phải trang trí. Cột trong
   * database là {@code jsonb}; thiếu khai báo này thì Hibernate gửi giá trị xuống như
   * {@code varchar} và PostgreSQL từ chối ngay ở lệnh INSERT đầu tiên:
   * <em>column "job_params" is of type jsonb but expression is of type character varying</em>.
   * {@code columnDefinition} chỉ ảnh hưởng lúc sinh DDL, không đổi được kiểu tham số gửi đi.
   *
   * <p>Hệ quả nếu sai: mọi job đều chết ngay khi mở bản ghi nhật ký, tức là chết trước cả khi
   * làm việc gì — và cũng không để lại dòng nhật ký nào để lần ra nguyên nhân.
   *
   * <p>Chuỗi truyền vào phải là JSON hợp lệ, vì PostgreSQL kiểm tra cú pháp khi ghi jsonb.
   */
  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "job_params", columnDefinition = "jsonb")
  private String jobParams;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 20)
  private JobStatus status = JobStatus.RUNNING;

  @Column(name = "started_at", nullable = false)
  private OffsetDateTime startedAt;

  @Column(name = "finished_at")
  private OffsetDateTime finishedAt;

  @Column(name = "processed_count", nullable = false)
  private Integer processedCount = 0;

  @Column(name = "error_count", nullable = false)
  private Integer errorCount = 0;

  @Column(name = "message", columnDefinition = "text")
  private String message;

  @Column(name = "triggered_by")
  private Long triggeredBy;

  /** Thời lượng chạy; trả về {@code null} khi job chưa kết thúc. */
  public Duration duration() {
    return finishedAt == null ? null : Duration.between(startedAt.toInstant(), finishedAt.toInstant());
  }
}
