package vn.cty.chamcong.domain.calc;

import java.math.BigDecimal;
import java.util.List;

/** Tổng hợp bảo hiểm bắt buộc của một phiếu lương. */
public record InsuranceResult(List<InsuranceLine> lines,
                              BigDecimal employeeTotal,
                              BigDecimal employerTotal) {

    public InsuranceLine line(String code) {
        return lines.stream()
                .filter(l -> l.code().equals(code))
                .findFirst()
                .orElse(null);
    }
}
