package vn.cty.chamcong.app.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import vn.cty.chamcong.domain.entities.ReportPayroll;

/** Một dòng thống kê lương trả ra cho client. */
@Data
@AllArgsConstructor
@NoArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ReportPayrollResponse {

  private Long id;
  private String scopeType;
  private Long scopeId;
  private String scopeCode;
  private String scopeName;
  private Long departmentId;
  private String periodType;
  private String periodKey;
  private LocalDate fromDate;
  private LocalDate toDate;

  private Integer employeeCount;
  private Integer payslipCount;

  private BigDecimal totalActualWorkDays;
  private Long totalOtMinutes;

  private BigDecimal totalSalaryByWorkday;
  private BigDecimal totalOtAmount;
  private BigDecimal totalAllowance;
  private BigDecimal totalGross;
  private BigDecimal totalInsuranceEmployee;
  private BigDecimal totalInsuranceEmployer;
  private BigDecimal totalPit;
  private BigDecimal totalNet;
  private BigDecimal totalEmployerCost;

  private BigDecimal avgGross;
  private BigDecimal avgNet;
  private BigDecimal minNet;
  private BigDecimal maxNet;
  private BigDecimal medianNet;

  private OffsetDateTime calculatedAt;

  public static ReportPayrollResponse from(ReportPayroll r) {
    ReportPayrollResponse res = new ReportPayrollResponse();
    res.setId(r.getId());
    res.setScopeType(r.getScopeType().name());
    res.setScopeId(r.getScopeId());
    res.setScopeCode(r.getScopeCode());
    res.setScopeName(r.getScopeName());
    res.setDepartmentId(r.getDepartmentId());
    res.setPeriodType(r.getPeriodType().name());
    res.setPeriodKey(r.getPeriodKey());
    res.setFromDate(r.getFromDate());
    res.setToDate(r.getToDate());
    res.setEmployeeCount(r.getEmployeeCount());
    res.setPayslipCount(r.getPayslipCount());
    res.setTotalActualWorkDays(r.getTotalActualWorkDays());
    res.setTotalOtMinutes(r.getTotalOtMinutes());
    res.setTotalSalaryByWorkday(r.getTotalSalaryByWorkday());
    res.setTotalOtAmount(r.getTotalOtAmount());
    res.setTotalAllowance(r.getTotalAllowance());
    res.setTotalGross(r.getTotalGross());
    res.setTotalInsuranceEmployee(r.getTotalInsuranceEmployee());
    res.setTotalInsuranceEmployer(r.getTotalInsuranceEmployer());
    res.setTotalPit(r.getTotalPit());
    res.setTotalNet(r.getTotalNet());
    res.setTotalEmployerCost(r.getTotalEmployerCost());
    res.setAvgGross(r.getAvgGross());
    res.setAvgNet(r.getAvgNet());
    res.setMinNet(r.getMinNet());
    res.setMaxNet(r.getMaxNet());
    res.setMedianNet(r.getMedianNet());
    res.setCalculatedAt(r.getCalculatedAt());
    return res;
  }
}
