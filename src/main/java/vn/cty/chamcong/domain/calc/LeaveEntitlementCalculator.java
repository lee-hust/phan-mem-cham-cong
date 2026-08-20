package vn.cty.chamcong.domain.calc;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

/**
 * Tính số ngày phép năm được hưởng.
 *
 * <p>Căn cứ Điều 113 và Điều 114 Bộ luật Lao động 2019: người làm đủ 12 tháng được 12 ngày phép
 * (điều kiện bình thường), cứ đủ 5 năm làm việc cho một người sử dụng lao động thì được thêm
 * 1 ngày. Người làm chưa đủ 12 tháng thì số ngày phép tính theo tỷ lệ tương ứng với số tháng
 * làm việc (Điều 66 Nghị định 145/2020/NĐ-CP).
 */
public final class LeaveEntitlementCalculator {

    /**
     * @param hireDate           ngày vào làm
     * @param year               năm cần tính quỹ phép
     * @param baseDays           số ngày phép cơ bản, đọc từ sys.config leave.annual_base_days
     * @param seniorityStepYears cứ bao nhiêu năm thâm niên thì thêm 1 ngày
     * @param resignDate         ngày nghỉ việc, null nếu còn làm
     */
    public BigDecimal entitledDays(LocalDate hireDate,
                                   int year,
                                   int baseDays,
                                   int seniorityStepYears,
                                   LocalDate resignDate) {
        LocalDate yearStart = LocalDate.of(year, 1, 1);
        LocalDate yearEnd = LocalDate.of(year, 12, 31);

        if (hireDate.isAfter(yearEnd)) {
            return BigDecimal.ZERO;
        }
        if (resignDate != null && resignDate.isBefore(yearStart)) {
            return BigDecimal.ZERO;
        }

        BigDecimal full = BigDecimal.valueOf(baseDays + seniorityBonusDays(hireDate, year, seniorityStepYears));

        LocalDate from = hireDate.isAfter(yearStart) ? hireDate : yearStart;
        LocalDate to = (resignDate != null && resignDate.isBefore(yearEnd)) ? resignDate : yearEnd;
        int months = workedMonths(from, to);
        if (months >= 12) {
            return full.setScale(1, RoundingMode.HALF_UP);
        }
        return full.multiply(BigDecimal.valueOf(months))
                .divide(BigDecimal.valueOf(12), 1, RoundingMode.HALF_UP);
    }

    /** Số ngày phép cộng thêm theo thâm niên, tính tại thời điểm cuối năm. */
    public int seniorityBonusDays(LocalDate hireDate, int year, int stepYears) {
        if (stepYears <= 0) {
            return 0;
        }
        int years = java.time.Period.between(hireDate, LocalDate.of(year, 12, 31)).getYears();
        return years < 0 ? 0 : years / stepYears;
    }

    /**
     * Số tháng làm việc trong năm. Một tháng lẻ được tính tròn nếu làm từ 15 ngày trở lên
     * trong tháng đó — quy ước phổ biến, cấu hình lại nếu nội quy công ty khác.
     */
    int workedMonths(LocalDate from, LocalDate to) {
        if (to.isBefore(from)) {
            return 0;
        }
        int months = 0;
        LocalDate cursor = from.withDayOfMonth(1);
        while (!cursor.isAfter(to)) {
            LocalDate monthStart = cursor;
            LocalDate monthEnd = cursor.withDayOfMonth(cursor.lengthOfMonth());
            LocalDate effFrom = from.isAfter(monthStart) ? from : monthStart;
            LocalDate effTo = to.isBefore(monthEnd) ? to : monthEnd;
            long days = java.time.temporal.ChronoUnit.DAYS.between(effFrom, effTo) + 1;
            if (days >= 15) {
                months++;
            }
            cursor = cursor.plusMonths(1);
        }
        return months;
    }
}
