package vn.cty.chamcong.domain.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import vn.cty.chamcong.domain.enums.ContractType;

/**
 * Hợp đồng lao động — nguồn của lương cơ bản và lương đóng bảo hiểm khi tính lương.
 */
@Entity
@Table(name = "employee_contract", schema = "org")
@Getter
@Setter
@NoArgsConstructor
public class EmployeeContract {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "employee_id", nullable = false)
    private Long employeeId;

    @Column(name = "contract_no", nullable = false, unique = true, length = 50)
    private String contractNo;

    @Enumerated(EnumType.STRING)
    @Column(name = "contract_type", nullable = false, length = 30)
    private ContractType contractType;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date")
    private LocalDate endDate;

    @Column(name = "signed_date")
    private LocalDate signedDate;

    @Column(name = "base_salary", nullable = false, precision = 15, scale = 2)
    private BigDecimal baseSalary = BigDecimal.ZERO;

    @Column(name = "insurance_salary", nullable = false, precision = 15, scale = 2)
    private BigDecimal insuranceSalary = BigDecimal.ZERO;

    /** Tỷ lệ hưởng lương, thử việc tối thiểu 85% theo Điều 26 BLLĐ 2019. */
    @Column(name = "salary_rate", nullable = false, precision = 5, scale = 4)
    private BigDecimal salaryRate = BigDecimal.ONE;

    @Column(nullable = false, length = 20)
    private String status = "ACTIVE";

    @Column(name = "file_url", length = 500)
    private String fileUrl;

    @Column(length = 500)
    private String note;

    public boolean isEffectiveOn(LocalDate date) {
        if (date.isBefore(startDate)) {
            return false;
        }
        return endDate == null || !date.isAfter(endDate);
    }
}
