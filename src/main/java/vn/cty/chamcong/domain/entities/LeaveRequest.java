package vn.cty.chamcong.domain.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import vn.cty.chamcong.domain.enums.RequestStatus;

/** Đơn xin nghỉ phép. */
@Entity
@Table(name = "leave_request", schema = "att")
@Getter
@Setter
@NoArgsConstructor
public class LeaveRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "request_no", nullable = false, unique = true, length = 30)
    private String requestNo;

    @Column(name = "employee_id", nullable = false)
    private Long employeeId;

    @Column(name = "leave_type_id", nullable = false)
    private Long leaveTypeId;

    @Column(name = "from_date", nullable = false)
    private LocalDate fromDate;

    @Column(name = "from_session", nullable = false, length = 10)
    private String fromSession = "FULL";

    @Column(name = "to_date", nullable = false)
    private LocalDate toDate;

    @Column(name = "to_session", nullable = false, length = 10)
    private String toSession = "FULL";

    @Column(name = "total_days", nullable = false, precision = 6, scale = 2)
    private BigDecimal totalDays;

    @Column(nullable = false, length = 1000)
    private String reason;

    @Column(name = "handover_to_id")
    private Long handoverToId;

    @Column(name = "attachment_url", length = 500)
    private String attachmentUrl;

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

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt = OffsetDateTime.now();

    @Version
    @Column(nullable = false)
    private Long version = 0L;
}
