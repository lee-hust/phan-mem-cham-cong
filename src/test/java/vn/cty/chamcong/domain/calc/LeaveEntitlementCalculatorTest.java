package vn.cty.chamcong.domain.calc;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/** Quỹ phép năm theo Điều 113, 114 BLLĐ 2019 và Điều 66 NĐ 145/2020. */
@DisplayName("LeaveEntitlementCalculator — quỹ phép năm")
class LeaveEntitlementCalculatorTest {

    private final LeaveEntitlementCalculator calc = new LeaveEntitlementCalculator();

    @Test
    @DisplayName("24 — vào làm 01/07 thì phép năm đó là 6 ngày")
    void proratedForMidYearHire() {
        assertThat(calc.entitledDays(LocalDate.of(2026, 7, 1), 2026, 12, 5, null))
                .isEqualByComparingTo("6.0");
    }

    @Test
    @DisplayName("làm đủ năm thứ 7 được 12 + 1 ngày thâm niên")
    void seniorityBonus() {
        assertThat(calc.entitledDays(LocalDate.of(2020, 1, 1), 2026, 12, 5, null))
                .isEqualByComparingTo("13.0");
        assertThat(calc.seniorityBonusDays(LocalDate.of(2020, 1, 1), 2026, 5)).isEqualTo(1);
    }

    @Test
    @DisplayName("nghỉ việc giữa năm thì phép cũng tính theo tỷ lệ")
    void proratedForResignation() {
        assertThat(calc.entitledDays(
                LocalDate.of(2020, 1, 1), 2026, 12, 5, LocalDate.of(2026, 6, 30)))
                .isEqualByComparingTo("6.5");
    }

    @Test
    @DisplayName("vào làm sau khi năm đã kết thúc thì không có phép")
    void hiredAfterYear() {
        assertThat(calc.entitledDays(LocalDate.of(2027, 3, 1), 2026, 12, 5, null))
                .isEqualByComparingTo("0");
    }
}
