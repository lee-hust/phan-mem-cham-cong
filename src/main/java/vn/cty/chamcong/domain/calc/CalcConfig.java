package vn.cty.chamcong.domain.calc;

import java.time.LocalTime;
import vn.cty.chamcong.domain.enums.MinuteRounding;
import vn.cty.chamcong.domain.enums.MissingPunchPolicy;
import vn.cty.chamcong.domain.enums.PairStrategy;

/**
 * Tham số điều khiển engine tính công.
 *
 * <p>Toàn bộ giá trị đọc từ bảng {@code sys.config} lúc chạy — nguyên tắc số 5 trong CLAUDE.md:
 * không hardcode hằng số nghiệp vụ trong code Java.
 *
 * @param duplicateWindowSeconds hai punch cách nhau ít hơn ngần này giây coi là một
 * @param pairStrategy           cách ghép cặp punch vào-ra
 * @param nightStart             giờ bắt đầu ban đêm (Điều 106 BLLĐ, mặc định 22:00)
 * @param nightEnd               giờ kết thúc ban đêm (mặc định 06:00)
 * @param roundingMinutes        đơn vị làm tròn phút OT, 1 = không làm tròn
 * @param roundingMode           chiều làm tròn phút OT
 * @param missingPunchPolicy     cách xử lý ngày thiếu punch
 */
public record CalcConfig(
        int duplicateWindowSeconds,
        PairStrategy pairStrategy,
        LocalTime nightStart,
        LocalTime nightEnd,
        int roundingMinutes,
        MinuteRounding roundingMode,
        MissingPunchPolicy missingPunchPolicy) {

    public CalcConfig {
        if (duplicateWindowSeconds < 0) {
            throw new IllegalArgumentException("duplicateWindowSeconds không được âm");
        }
        if (roundingMinutes < 1) {
            throw new IllegalArgumentException("roundingMinutes phải >= 1");
        }
    }

    /** Cấu hình mặc định khớp seed trong V4__seed_master_data.sql. */
    public static CalcConfig defaults() {
        return new CalcConfig(
                60,
                PairStrategy.FIRST_LAST,
                LocalTime.of(22, 0),
                LocalTime.of(6, 0),
                1,
                MinuteRounding.FLOOR,
                MissingPunchPolicy.FLAG);
    }

    /** Áp quy tắc làm tròn cho số phút OT. */
    public long applyRounding(long minutes) {
        if (roundingMinutes <= 1 || minutes <= 0) {
            return Math.max(0, minutes);
        }
        long unit = roundingMinutes;
        long quotient = minutes / unit;
        long remainder = minutes % unit;
        if (remainder == 0) {
            return minutes;
        }
        return switch (roundingMode) {
            case FLOOR -> quotient * unit;
            case CEIL -> (quotient + 1) * unit;
            case HALF_UP -> remainder * 2 >= unit ? (quotient + 1) * unit : quotient * unit;
        };
    }
}
