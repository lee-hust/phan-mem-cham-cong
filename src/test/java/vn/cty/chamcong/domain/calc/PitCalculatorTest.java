package vn.cty.chamcong.domain.calc;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Thuế thu nhập cá nhân — biểu 5 bậc áp dụng từ kỳ tính thuế 2026. */
@DisplayName("PitCalculator — thuế TNCN luỹ tiến")
class PitCalculatorTest {

    private final PitCalculator calc = new PitCalculator();

    private static final TaxSetting SETTING_2026 =
            new TaxSetting(bd(15_500_000), bd(6_200_000));

    private static final List<TaxBracket> BRACKETS_2026 = List.of(
            new TaxBracket(1, bd(0),           bd(10_000_000),  rate("0.05"), bd(0)),
            new TaxBracket(2, bd(10_000_000),  bd(30_000_000),  rate("0.10"), bd(500_000)),
            new TaxBracket(3, bd(30_000_000),  bd(60_000_000),  rate("0.20"), bd(3_500_000)),
            new TaxBracket(4, bd(60_000_000),  bd(100_000_000), rate("0.30"), bd(9_500_000)),
            new TaxBracket(5, bd(100_000_000), null,            rate("0.35"), bd(14_500_000)));

    private static BigDecimal bd(long v) {
        return BigDecimal.valueOf(v);
    }

    private static BigDecimal rate(String v) {
        return new BigDecimal(v);
    }

    @Test
    @DisplayName("21 — thu nhập tính thuế 45 triệu thì thuế là 5,5 triệu")
    void progressiveTax() {
        assertThat(calc.tax(bd(45_000_000), BRACKETS_2026)).isEqualByComparingTo("5500000");
    }

    @ParameterizedTest(name = "thu nhập tính thuế {0} đ → thuế {1} đ")
    @CsvSource({
            "5000000,    250000",
            "10000000,   500000",
            "20000000,   1500000",
            "30000000,   2500000",
            "45000000,   5500000",
            "60000000,   8500000",
            "100000000,  20500000",
            "150000000,  38000000"
    })
    @DisplayName("hai cách tính (luỹ tiến và rút gọn) luôn cho cùng kết quả")
    void progressiveMatchesQuickDeduction(long assessable, long expected) {
        BigDecimal income = bd(assessable);
        assertThat(calc.tax(income, BRACKETS_2026)).isEqualByComparingTo(BigDecimal.valueOf(expected));
        assertThat(calc.taxQuick(income, BRACKETS_2026)).isEqualByComparingTo(BigDecimal.valueOf(expected));
    }

    @Test
    @DisplayName("22 — thu nhập sau giảm trừ âm thì thuế bằng 0, không âm")
    void noNegativeTax() {
        BigDecimal assessable = calc.assessableIncome(
                bd(18_000_000), bd(1_890_000), 1, SETTING_2026);

        assertThat(assessable).isEqualByComparingTo("0");
        assertThat(calc.tax(assessable, BRACKETS_2026)).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("giảm trừ người phụ thuộc được nhân theo số người")
    void dependentDeduction() {
        BigDecimal withoutDependents = calc.assessableIncome(
                bd(50_000_000), bd(3_000_000), 0, SETTING_2026);
        BigDecimal withTwo = calc.assessableIncome(
                bd(50_000_000), bd(3_000_000), 2, SETTING_2026);

        assertThat(withoutDependents.subtract(withTwo))
                .isEqualByComparingTo("12400000");
    }
}
