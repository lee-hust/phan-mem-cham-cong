package vn.cty.chamcong.domain.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import vn.cty.chamcong.domain.enums.RequestStatus;

/** Đơn giải trình / bổ sung công: quên chấm, chấm sai giờ, đi muộn có lý do. */
@Entity
@Table(name = "adjustment_request", schema = "att")
@Getter
@Setter
@NoArgsConstructor
public class AdjustmentRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "request_no", nullable = false, unique = true, length = 30)
    private String requestNo;

    @Column(name = "employee_id", nullable = false)
    private Long employeeId;

    @Column(name = "work_date", nullable = false)
    private LocalDate workDate;

    @Column(name = "adjustment_type", nullable = false, length = 30)
    private String adjustmentType;

    @Column(name = "proposed_check_in")
    private Instant proposedCheckIn;

    @Column(name = "proposed_check_out")
    private Instant proposedCheckOut;

    @Column(nullable = false, length = 1000)
    private String reason;

    @Column(name = "evidence_url", length = 500)
    private String evidenceUrl;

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

    @Version
    @Column(nullable = false)
    private Long version = 0L;
}
