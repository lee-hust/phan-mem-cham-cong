package vn.cty.chamcong.domain.calc;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * Tính thuế thu nhập cá nhân theo biểu luỹ tiến từng phần.
 *
 * <p>Lớp thuần, không phụ thuộc Spring. Biểu thuế và mức giảm trừ được truyền vào từ
 * {@code pay.tax_bracket} / {@code pay.tax_setting} theo {@code effective_from} của kỳ lương —
 * nhờ vậy tính lại lương kỳ quá khứ vẫn đúng luật của thời điểm đó.
 */
public final class PitCalculator {

    private static final int SCALE = 0;

    /**
     * Thu nhập tính thuế = thu nhập chịu thuế − bảo hiểm NLĐ đóng
     * − giảm trừ bản thân − giảm trừ người phụ thuộc. Không âm.
     */
    public BigDecimal assessableIncome(BigDecimal taxableIncome,
                                       BigDecimal employeeInsurance,
                                       int dependentCount,
                                       TaxSetting setting) {
        BigDecimal result = taxableIncome
                .subtract(nullToZero(employeeInsurance))
                .subtract(setting.personalDeduction())
                .subtract(setting.dependentDeduction().multiply(BigDecimal.valueOf(dependentCount)));
        return result.signum() > 0 ? result : BigDecimal.ZERO;
    }

    /**
     * Thuế theo phương pháp luỹ tiến từng phần — cộng dồn thuế của từng bậc.
     * Đây là cách tính chuẩn, dùng làm nguồn sự thật.
     */
    public BigDecimal tax(BigDecimal assessableIncome, List<TaxBracket> brackets) {
        if (assessableIncome == null || assessableIncome.signum() <= 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal total = BigDecimal.ZERO;
        for (TaxBracket b : brackets) {
            BigDecimal upper = b.toAmount() == null ? assessableIncome
                    : b.toAmount().min(assessableIncome);
            BigDecimal portion = upper.subtract(b.fromAmount());
            if (portion.signum() > 0) {
                total = total.add(portion.multiply(b.rate()));
            }
        }
        return total.setScale(SCALE, RoundingMode.HALF_UP);
    }

    /**
     * Thuế theo công thức rút gọn: thuế = thu nhập tính thuế × thuế suất − số trừ nhanh.
     * Dùng để đối chiếu chéo với {@link #tax}; hai cách phải cho cùng kết quả.
     */
    public BigDecimal taxQuick(BigDecimal assessableIncome, List<TaxBracket> brackets) {
        if (assessableIncome == null || assessableIncome.signum() <= 0) {
            return BigDecimal.ZERO;
        }
        for (TaxBracket b : brackets) {
            if (b.contains(assessableIncome)) {
                return assessableIncome.multiply(b.rate())
                        .subtract(b.quickDeduction())
                        .setScale(SCALE, RoundingMode.HALF_UP);
            }
        }
        throw new IllegalStateException(
                "Biểu thuế không phủ hết thu nhập tính thuế: " + assessableIncome);
    }

    private static BigDecimal nullToZero(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }
}
