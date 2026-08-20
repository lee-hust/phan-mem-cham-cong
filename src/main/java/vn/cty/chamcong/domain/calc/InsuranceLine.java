package vn.cty.chamcong.domain.calc;

import java.math.BigDecimal;

/** Kết quả tính một quỹ bảo hiểm cho một nhân viên trong một kỳ lương. */
public record InsuranceLine(String code,
                            BigDecimal base,
                            BigDecimal employeeAmount,
                            BigDecimal employerAmount) {
}
