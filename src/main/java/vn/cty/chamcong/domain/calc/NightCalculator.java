package vn.cty.chamcong.domain.calc;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Tính số phút làm việc rơi vào ban đêm.
 *
 * <p>Theo Điều 106 Bộ luật Lao động 2019, giờ làm việc ban đêm được tính từ 22:00 đến 06:00
 * sáng hôm sau. Khoảng này cấu hình được qua {@code sys.config attendance.night_start / night_end}.
 */
public final class NightCalculator {

    private NightCalculator() {
    }

    /**
     * Sinh các khung ban đêm phủ trọn khoảng quan tâm.
     *
     * <p>Khung đêm luôn bắt đầu ở {@code nightStart} của một ngày và kết thúc ở {@code nightEnd}
     * của ngày kế tiếp khi {@code nightEnd <= nightStart} (trường hợp 22:00 → 06:00).
     */
    public static List<TimeRange> nightWindows(Instant from, Instant to, ZoneId zone,
                                               LocalTime nightStart, LocalTime nightEnd) {
        List<TimeRange> windows = new ArrayList<>();
        if (from == null || to == null || !to.isAfter(from)) {
            return windows;
        }
        LocalDate firstDay = ZonedDateTime.ofInstant(from, zone).toLocalDate().minusDays(1);
        LocalDate lastDay = ZonedDateTime.ofInstant(to, zone).toLocalDate().plusDays(1);
        boolean crossesMidnight = !nightEnd.isAfter(nightStart);

        for (LocalDate d = firstDay; !d.isAfter(lastDay); d = d.plusDays(1)) {
            Instant start = ZonedDateTime.of(d, nightStart, zone).toInstant();
            LocalDate endDate = crossesMidnight ? d.plusDays(1) : d;
            Instant end = ZonedDateTime.of(endDate, nightEnd, zone).toInstant();
            if (end.isAfter(start)) {
                windows.add(new TimeRange(start, end));
            }
        }
        return windows;
    }

    /** Tổng số phút của các khoảng đã làm việc rơi vào ban đêm. */
    public static long nightMinutes(List<TimeRange> workedRanges, ZoneId zone, CalcConfig config) {
        if (workedRanges == null || workedRanges.isEmpty()) {
            return 0L;
        }
        Instant min = null;
        Instant max = null;
        for (TimeRange r : workedRanges) {
            if (min == null || r.from().isBefore(min)) {
                min = r.from();
            }
            if (max == null || r.to().isAfter(max)) {
                max = r.to();
            }
        }
        List<TimeRange> windows = nightWindows(min, max, zone, config.nightStart(), config.nightEnd());
        long total = 0;
        for (TimeRange w : windows) {
            total += TimeRange.totalOverlapMinutes(workedRanges, w);
        }
        return total;
    }
}
