package vn.cty.chamcong.domain.calc;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import vn.cty.chamcong.domain.enums.CeilingBase;

/** Bảo hiểm bắt buộc — tỷ lệ và trần đóng áp dụng 2026. */
@DisplayName("InsuranceCalculator — bảo hiểm bắt buộc")
class InsuranceCalculatorTest {

    private final InsuranceCalculator calc = new InsuranceCalculator();

    private static final BigDecimal REFERENCE = BigDecimal.valueOf(2_340_000);
    private static final BigDecimal MIN_WAGE_REGION_1 = BigDecimal.valueOf(5_310_000);

    private static final List<InsurancePolicy> POLICIES = List.of(
            new InsurancePolicy("BHXH", new BigDecimal("0.08"),  new BigDecimal("0.17"),
                    CeilingBase.REFERENCE, BigDecimal.valueOf(20)),
            new InsurancePolicy("BHYT", new BigDecimal("0.015"), new BigDecimal("0.03"),
                    CeilingBase.REFERENCE, BigDecimal.valueOf(20)),
            new InsurancePolicy("BHTN", new BigDecimal("0.01"),  new BigDecimal("0.01"),
                    CeilingBase.MIN_WAGE_REGION, BigDecimal.valueOf(20)));

    @Test
    @DisplayName("23 — lương đóng 60 triệu bị chặn ở trần 46,8 triệu với BHXH và BHYT")
    void ceilingApplied() {
        InsuranceResult r = calc.calculate(BigDecimal.valueOf(60_000_000),
                REFERENCE, MIN_WAGE_REGION_1, POLICIES);

        assertThat(r.line("BHXH").base()).isEqualByComparingTo("46800000");
        assertThat(r.line("BHYT").base()).isEqualByComparingTo("46800000");
        assertThat(r.line("BHXH").employeeAmount()).isEqualByComparingTo("3744000");
    }

    @Test
    @DisplayName("trần BHTN tính theo lương tối thiểu vùng, không phải mức tham chiếu")
    void unemploymentUsesRegionalMinimumWage() {
        InsuranceResult r = calc.calculate(BigDecimal.valueOf(120_000_000),
                REFERENCE, MIN_WAGE_REGION_1, POLICIES);

        assertThat(r.line("BHTN").base())
                .as("20 x 5.310.000 = 106.200.000")
                .isEqualByComparingTo("106200000");
    }

    @Test
    @DisplayName("lương dưới trần thì đóng đúng 10,5% (NLĐ) và 21% (3 quỹ trong test)")
    void belowCeiling() {
        InsuranceResult r = calc.calculate(BigDecimal.valueOf(20_000_000),
                REFERENCE, MIN_WAGE_REGION_1, POLICIES);

        assertThat(r.employeeTotal()).isEqualByComparingTo("2100000");
        assertThat(r.employerTotal()).isEqualByComparingTo("4200000");
    }
}
