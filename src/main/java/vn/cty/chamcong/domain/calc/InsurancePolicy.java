package vn.cty.chamcong.domain.calc;

import java.math.BigDecimal;
import vn.cty.chamcong.domain.enums.CeilingBase;

/**
 * Một quỹ bảo hiểm bắt buộc — bản chiếu của {@code pay.insurance_policy}.
 *
 * @param code               BHXH / BHYT / BHTN / BHTNLD
 * @param employeeRate       tỷ lệ người lao động đóng, VD 0.08
 * @param employerRate       tỷ lệ đơn vị đóng, VD 0.17
 * @param ceilingBase        căn cứ tính trần
 * @param ceilingMultiplier  bội số trần, VD 20
 */
public record InsurancePolicy(String code,
                              BigDecimal employeeRate,
                              BigDecimal employerRate,
                              CeilingBase ceilingBase,
                              BigDecimal ceilingMultiplier) {
}
