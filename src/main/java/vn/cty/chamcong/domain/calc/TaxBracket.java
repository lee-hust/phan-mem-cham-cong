package vn.cty.chamcong.domain.calc;

import java.math.BigDecimal;

/**
 * Một bậc của biểu thuế thu nhập cá nhân luỹ tiến từng phần — bản chiếu của {@code pay.tax_bracket}.
 *
 * @param order          thứ tự bậc, bắt đầu từ 1
 * @param fromAmount     cận dưới thu nhập tính thuế (không bao gồm)
 * @param toAmount       cận trên (bao gồm), null nghĩa là bậc cao nhất
 * @param rate           thuế suất, VD 0.20 cho 20%
 * @param quickDeduction số trừ nhanh dùng cho công thức rút gọn
 */
public record TaxBracket(int order,
                         BigDecimal fromAmount,
                         BigDecimal toAmount,
                         BigDecimal rate,
                         BigDecimal quickDeduction) {

    public boolean contains(BigDecimal amount) {
        if (amount.compareTo(fromAmount) <= 0) {
            return false;
        }
        return toAmount == null || amount.compareTo(toAmount) <= 0;
    }
}
