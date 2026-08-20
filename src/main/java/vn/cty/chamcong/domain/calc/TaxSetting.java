package vn.cty.chamcong.domain.calc;

import java.math.BigDecimal;

/**
 * Mức giảm trừ gia cảnh có hiệu lực tại kỳ lương — bản chiếu của {@code pay.tax_setting}.
 *
 * <p>Từ kỳ tính thuế 2026: bản thân 15.500.000 đ, người phụ thuộc 6.200.000 đ
 * (Nghị quyết 110/2025/UBTVQH15).
 */
public record TaxSetting(BigDecimal personalDeduction, BigDecimal dependentDeduction) {
}
