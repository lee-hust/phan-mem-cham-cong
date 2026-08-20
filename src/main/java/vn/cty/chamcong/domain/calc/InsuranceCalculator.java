package vn.cty.chamcong.domain.calc;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Tính các khoản bảo hiểm bắt buộc.
 *
 * <p>Trần đóng khác nhau giữa các quỹ: BHXH và BHYT lấy bội số của mức tham chiếu,
 * BHTN lấy bội số của lương tối thiểu vùng nơi người lao động làm việc.
 */
public final class InsuranceCalculator {

    public InsuranceResult calculate(BigDecimal insuranceSalary,
                                     BigDecimal referenceSalary,
                                     BigDecimal minWageRegion,
                                     List<InsurancePolicy> policies) {
        List<InsuranceLine> lines = new ArrayList<>();
        BigDecimal employeeTotal = BigDecimal.ZERO;
        BigDecimal employerTotal = BigDecimal.ZERO;

        for (InsurancePolicy p : policies) {
            BigDecimal base = applyCeiling(insuranceSalary, referenceSalary, minWageRegion, p);
            BigDecimal employee = round(base.multiply(p.employeeRate()));
            BigDecimal employer = round(base.multiply(p.employerRate()));
            lines.add(new InsuranceLine(p.code(), base, employee, employer));
            employeeTotal = employeeTotal.add(employee);
            employerTotal = employerTotal.add(employer);
        }
        return new InsuranceResult(List.copyOf(lines), employeeTotal, employerTotal);
    }

    /** Căn cứ đóng sau khi chặn trần. */
    public BigDecimal applyCeiling(BigDecimal insuranceSalary,
                                   BigDecimal referenceSalary,
                                   BigDecimal minWageRegion,
                                   InsurancePolicy policy) {
        BigDecimal ceiling = switch (policy.ceilingBase()) {
            case REFERENCE -> referenceSalary.multiply(policy.ceilingMultiplier());
            case MIN_WAGE_REGION -> minWageRegion.multiply(policy.ceilingMultiplier());
            case NONE -> null;
        };
        if (ceiling == null) {
            return insuranceSalary;
        }
        return insuranceSalary.min(ceiling);
    }

    private static BigDecimal round(BigDecimal v) {
        return v.setScale(0, RoundingMode.HALF_UP);
    }
}
