package vn.cty.chamcong.domain.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import vn.cty.chamcong.domain.enums.InvalidReason;

/**
 * Log chấm công thô.
 *
 * <p><b>APPEND ONLY</b> — nguyên tắc số 1 trong CLAUDE.md. Không bao giờ UPDATE hay DELETE
 * bản ghi ở bảng này. Punch sai thì đánh dấu {@code valid = false}; punch thiếu thì bù bằng
 * đơn giải trình được duyệt.
 *
 * <p>Bảng được phân mảnh theo tháng trên cột {@code punch_time}. Hibernate làm việc bình thường
 * với bảng cha, PostgreSQL tự định tuyến xuống partition tương ứng.
 */
@Entity
@Table(name = "raw_punch", schema = "att")
@Getter
@Setter
@NoArgsConstructor
public class RawPunch {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "company_id", nullable = false)
    private Long companyId;

    @Column(name = "employee_id")
    private Long employeeId;

    @Column(name = "device_id")
    private Long deviceId;

    @Column(name = "enroll_no", length = 30)
    private String enrollNo;

    @Column(name = "punch_time", nullable = false)
    private Instant punchTime;

    /** Ngày công quy chiếu; với ca đêm có thể lệch với ngày lịch của {@code punchTime}. */
    @Column(name = "work_date", nullable = false)
    private LocalDate workDate;

    @Column(nullable = false, length = 20)
    private String source;

    @Column(name = "punch_type", nullable = false, length = 15)
    private String punchType = "AUTO";

    @Column(name = "verify_mode", length = 15)
    private String verifyMode;

    @Column(precision = 10, scale = 7)
    private BigDecimal latitude;

    @Column(precision = 10, scale = 7)
    private BigDecimal longitude;

    @Column(name = "accuracy_m", precision = 8, scale = 2)
    private BigDecimal accuracyM;

    @Column(name = "matched_branch_id")
    private Long matchedBranchId;

    @Column(name = "distance_m", precision = 10, scale = 2)
    private BigDecimal distanceM;

    @Column(name = "photo_url", length = 500)
    private String photoUrl;

    @Column(name = "device_uuid", length = 100)
    private String deviceUuid;

    @Column(name = "app_version", length = 30)
    private String appVersion;

    @Column(name = "ip_address", length = 45)
    private String ipAddress;

    @Column(name = "is_mock_location", nullable = false)
    private boolean mockLocation;

    @Column(name = "is_valid", nullable = false)
    private boolean valid = true;

    @Column(name = "invalid_reason", length = 50)
    private String invalidReason;

    @Column(name = "dedupe_hash", nullable = false, length = 64)
    private String dedupeHash;

    @Column(name = "import_batch_id")
    private Long importBatchId;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt = OffsetDateTime.now();

    /** Đánh dấu punch không hợp lệ kèm lý do; không xoá bản ghi. */
    public void invalidate(InvalidReason reason) {
        this.valid = false;
        this.invalidReason = reason.name();
    }
}
