package vn.cty.chamcong.domain.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/** Loại nghỉ phép và các luật kèm theo. */
@Entity
@Table(name = "leave_type", schema = "att")
@Getter
@Setter
@NoArgsConstructor
public class LeaveType {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 30)
    private String code;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(name = "is_paid", nullable = false)
    private boolean paid = true;

    @Column(name = "paid_ratio", nullable = false, precision = 5, scale = 4)
    private BigDecimal paidRatio = BigDecimal.ONE;

    @Column(name = "deduct_annual_quota", nullable = false)
    private boolean deductAnnualQuota;

    @Column(name = "count_as_work_day", nullable = false)
    private boolean countAsWorkDay = true;

    /** Do quỹ BHXH chi trả (ốm đau, thai sản) — công ty không trả lương phần này. */
    @Column(name = "paid_by_insurance", nullable = false)
    private boolean paidByInsurance;

    @Column(name = "max_days_per_request", precision = 5, scale = 2)
    private BigDecimal maxDaysPerRequest;

    @Column(name = "max_days_per_year", precision = 5, scale = 2)
    private BigDecimal maxDaysPerYear;

    @Column(name = "min_advance_days", nullable = false)
    private short minAdvanceDays;

    @Column(name = "require_attachment", nullable = false)
    private boolean requireAttachment;

    @Column(name = "allow_half_day", nullable = false)
    private boolean allowHalfDay = true;

    @Column(name = "allow_backdate", nullable = false)
    private boolean allowBackdate = true;

    @Column(name = "gender_restriction", length = 10)
    private String genderRestriction;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;
}
