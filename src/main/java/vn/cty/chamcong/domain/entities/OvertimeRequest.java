package vn.cty.chamcong.domain.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import vn.cty.chamcong.domain.enums.RequestStatus;

/** Đơn đăng ký làm thêm giờ. */
@Entity
@Table(name = "overtime_request", schema = "att")
@Getter
@Setter
@NoArgsConstructor
public class OvertimeRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "request_no", nullable = false, unique = true, length = 30)
    private String requestNo;

    @Column(name = "employee_id", nullable = false)
    private Long employeeId;

    @Column(name = "work_date", nullable = false)
    private LocalDate workDate;

    @Column(name = "planned_from", nullable = false)
    private Instant plannedFrom;

    @Column(name = "planned_to", nullable = false)
    private Instant plannedTo;

    @Column(name = "planned_minutes", nullable = false)
    private int plannedMinutes;

    @Column(name = "ot_category", nullable = false, length = 20)
    private String otCategory = "WEEKDAY";

    @Column(nullable = false, length = 1000)
    private String reason;

    @Column(name = "project_code", length = 50)
    private String projectCode;

    @Column(name = "actual_minutes")
    private Integer actualMinutes;

    /** Số phút được duyệt; engine lấy min giữa số này và số phút làm thêm thực tế. */
    @Column(name = "approved_minutes")
    private Integer approvedMinutes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RequestStatus status = RequestStatus.DRAFT;

    @Column(name = "current_step", nullable = false)
    private short currentStep;

    @Column(name = "flow_id")
    private Long flowId;

    @Column(name = "submitted_at")
    private OffsetDateTime submittedAt;

    @Column(name = "completed_at")
    private OffsetDateTime completedAt;

    @Column(name = "reject_reason", length = 500)
    private String rejectReason;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt = OffsetDateTime.now();

    @Column(name = "created_by")
    private Long createdBy;

    @Version
    @Column(nullable = false)
    private Long version = 0L;
}
