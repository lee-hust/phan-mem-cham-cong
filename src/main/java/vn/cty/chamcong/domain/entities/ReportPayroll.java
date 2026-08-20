package vn.cty.chamcong.domain.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import vn.cty.chamcong.domain.enums.ReportPeriodType;
import vn.cty.chamcong.domain.enums.ReportScopeType;

/**
 * Một dòng thống kê lương đã tổng hợp sẵn từ {@code pay.payslip}.
 *
 * <p>Cùng cấu trúc khoá với {@link ReportAttendance}: ba cấp × hai chu kỳ trong một bảng.
 * Ngoài các số tổng còn giữ trung bình, nhỏ nhất, lớn nhất và trung vị — chỉ nhìn tổng quỹ
 * lương không thấy được mức lương trải ra sao, mà đó mới là thứ ban giám đốc hỏi.
 */
@Entity
@Table(name = "report_payroll", schema = "pay")
@Getter
@Setter
@NoArgsConstructor
public class ReportPayroll {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "id")
  private Long id;

  @Column(name = "company_id", nullable = false)
  private Long companyId;

  @Enumerated(EnumType.STRING)
  @Column(name = "scope_type", nullable = false, length = 15)
  private ReportScopeType scopeType;

  @Column(name = "scope_id", nullable = false)
  private Long scopeId = 0L;

  @Column(name = "scope_code", length = 50)
  private String scopeCode;

  @Column(name = "scope_name", length = 255)
  private String scopeName;

  @Column(name = "department_id")
  private Long departmentId;

  @Enumerated(EnumType.STRING)
  @Column(name = "period_type", nullable = false, length = 10)
  private ReportPeriodType periodType;

  @Column(name = "period_key", nullable = false, length = 7)
  private String periodKey;

  @Column(name = "period_year", nullable = false)
  private Short periodYear;

  @Column(name = "period_month")
  private Short periodMonth;

  @Column(name = "from_date", nullable = false)
  private LocalDate fromDate;

  @Column(name = "to_date", nullable = false)
  private LocalDate toDate;

  @Column(name = "employee_count", nullable = false)
  private Integer employeeCount = 0;

  @Column(name = "payslip_count", nullable = false)
  private Integer payslipCount = 0;

  @Column(name = "total_actual_work_days", nullable = false)
  private BigDecimal totalActualWorkDays = BigDecimal.ZERO;

  @Column(name = "total_paid_leave_days", nullable = false)
  private BigDecimal totalPaidLeaveDays = BigDecimal.ZERO;

  @Column(name = "total_unpaid_leave_days", nullable = false)
  private BigDecimal totalUnpaidLeaveDays = BigDecimal.ZERO;

  @Column(name = "total_ot_minutes", nullable = false)
  private Long totalOtMinutes = 0L;

  @Column(name = "total_base_salary", nullable = false)
  private BigDecimal totalBaseSalary = BigDecimal.ZERO;

  @Column(name = "total_salary_by_workday", nullable = false)
  private BigDecimal totalSalaryByWorkday = BigDecimal.ZERO;

  @Column(name = "total_ot_amount", nullable = false)
  private BigDecimal totalOtAmount = BigDecimal.ZERO;

  @Column(name = "total_allowance", nullable = false)
  private BigDecimal totalAllowance = BigDecimal.ZERO;

  @Column(name = "total_bonus", nullable = false)
  private BigDecimal totalBonus = BigDecimal.ZERO;

  @Column(name = "total_gross", nullable = false)
  private BigDecimal totalGross = BigDecimal.ZERO;

  @Column(name = "total_insurance_employee", nullable = false)
  private BigDecimal totalInsuranceEmployee = BigDecimal.ZERO;

  @Column(name = "total_insurance_employer", nullable = false)
  private BigDecimal totalInsuranceEmployer = BigDecimal.ZERO;

  @Column(name = "total_union_fee", nullable = false)
  private BigDecimal totalUnionFee = BigDecimal.ZERO;

  @Column(name = "total_taxable_income", nullable = false)
  private BigDecimal totalTaxableIncome = BigDecimal.ZERO;

  @Column(name = "total_pit", nullable = false)
  private BigDecimal totalPit = BigDecimal.ZERO;

  @Column(name = "total_other_deduction", nullable = false)
  private BigDecimal totalOtherDeduction = BigDecimal.ZERO;

  @Column(name = "total_net", nullable = false)
  private BigDecimal totalNet = BigDecimal.ZERO;

  @Column(name = "avg_gross", nullable = false)
  private BigDecimal avgGross = BigDecimal.ZERO;

  @Column(name = "avg_net", nullable = false)
  private BigDecimal avgNet = BigDecimal.ZERO;

  @Column(name = "min_net", nullable = false)
  private BigDecimal minNet = BigDecimal.ZERO;

  @Column(name = "max_net", nullable = false)
  private BigDecimal maxNet = BigDecimal.ZERO;

  @Column(name = "median_net", nullable = false)
  private BigDecimal medianNet = BigDecimal.ZERO;

  @Column(name = "total_employer_cost", nullable = false)
  private BigDecimal totalEmployerCost = BigDecimal.ZERO;

  @Column(name = "calculated_at", nullable = false)
  private OffsetDateTime calculatedAt;
}
