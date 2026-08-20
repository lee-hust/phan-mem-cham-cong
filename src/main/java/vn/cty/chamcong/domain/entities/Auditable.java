package vn.cty.chamcong.domain.entities;

import jakarta.persistence.Column;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.MappedSuperclass;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * Trường audit và cờ xoá mềm dùng chung cho các entity nghiệp vụ.
 *
 * <p>Theo chuẩn demo-service, mọi entity nghiệp vụ đều mang cột {@code deleted} và được đọc
 * qua {@code @Where(clause = "deleted = false")}. Hai bảng {@code att.raw_punch} và
 * {@code att.attendance_daily} là ngoại lệ tuyệt đối — CLAUDE.md mục 12 cấm xoá.
 */
@Getter
@Setter
@MappedSuperclass
@EntityListeners(AuditingEntityListener.class)
public abstract class Auditable {

  @CreatedDate
  @Column(name = "created_at", nullable = false, updatable = false)
  private OffsetDateTime createdAt;

  @CreatedBy
  @Column(name = "created_by", updatable = false)
  private Long createdBy;

  @LastModifiedDate
  @Column(name = "updated_at", nullable = false)
  private OffsetDateTime updatedAt;

  @LastModifiedBy
  @Column(name = "updated_by")
  private Long updatedBy;

  @Column(name = "deleted", nullable = false)
  private Boolean deleted = Boolean.FALSE;
}
