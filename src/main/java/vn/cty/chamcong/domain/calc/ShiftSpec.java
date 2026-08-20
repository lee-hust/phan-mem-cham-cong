package vn.cty.chamcong.domain.calc;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Đặc tả một ca làm việc — bản chiếu thuần Java của bảng {@code att.shift}.
 *
 * <p>Không phụ thuộc JPA/Spring để engine tính công unit-test được không cần container.
 */
public record ShiftSpec(
        Long id,
        String code,
        LocalTime startTime,
        LocalTime endTime,
        boolean crossMidnight,
        int breakMinutes,
        int standardWorkMinutes,
        int lateGraceMinutes,
        int earlyLeaveGraceMinutes,
        int checkInWindowBefore,
        int checkInWindowAfter,
        int checkOutWindowBefore,
        int checkOutWindowAfter,
        int minMinutesHalfDay,
        int minMinutesFullDay,
        boolean allowOtBefore,
        boolean allowOtAfter,
        int otMinMinutes,
        boolean otRequireRequest,
        List<BreakSpec> breaks) {

    public ShiftSpec {
        breaks = breaks == null ? List.of() : List.copyOf(breaks);
    }

    /** Mốc bắt đầu ca của ngày làm việc {@code workDate}. */
    public java.time.Instant expectedIn(LocalDate workDate, ZoneId zone) {
        return ZonedDateTime.of(workDate, startTime, zone).toInstant();
    }

    /** Mốc kết thúc ca; cộng thêm 1 ngày nếu ca qua nửa đêm. */
    public java.time.Instant expectedOut(LocalDate workDate, ZoneId zone) {
        LocalDate endDate = crossMidnight ? workDate.plusDays(1) : workDate;
        return ZonedDateTime.of(endDate, endTime, zone).toInstant();
    }

    /** Khoảng thời gian chuẩn của ca. */
    public TimeRange shiftWindow(LocalDate workDate, ZoneId zone) {
        return new TimeRange(expectedIn(workDate, zone), expectedOut(workDate, zone));
    }

    /**
     * Cửa sổ nhận punch quanh ca. Punch nằm ngoài cửa sổ này không được gắn vào ca.
     */
    public TimeRange punchWindow(LocalDate workDate, ZoneId zone) {
        return new TimeRange(
                expectedIn(workDate, zone).minusSeconds(checkInWindowBefore * 60L),
                expectedOut(workDate, zone).plusSeconds(checkOutWindowAfter * 60L));
    }

    /**
     * Các khoảng nghỉ giữa ca <b>không hưởng lương</b>, quy về mốc tuyệt đối.
     *
     * <p>Giờ nghỉ được neo vào cửa sổ ca: nếu giờ nghỉ nhỏ hơn giờ bắt đầu ca
     * (ca đêm nghỉ lúc 02:00) thì tự động dồn sang ngày hôm sau.
     */
    public List<TimeRange> unpaidBreakRanges(LocalDate workDate, ZoneId zone) {
        if (breaks.isEmpty()) {
            return List.of();
        }
        java.time.Instant shiftStart = expectedIn(workDate, zone);
        java.time.Instant shiftEnd = expectedOut(workDate, zone);
        List<TimeRange> result = new ArrayList<>();
        for (BreakSpec b : breaks) {
            if (b.paid()) {
                continue;
            }
            java.time.Instant from = anchor(b.startTime(), workDate, zone, shiftStart);
            java.time.Instant to = anchor(b.endTime(), workDate, zone, from);
            TimeRange range = new TimeRange(from, to).intersect(new TimeRange(shiftStart, shiftEnd));
            if (range != null) {
                result.add(range);
            }
        }
        Collections.sort(result);
        return result;
    }

    private static java.time.Instant anchor(LocalTime time, LocalDate workDate, ZoneId zone,
                                            java.time.Instant notBefore) {
        java.time.Instant candidate = ZonedDateTime.of(workDate, time, zone).toInstant();
        while (candidate.isBefore(notBefore)) {
            candidate = candidate.plusSeconds(86400L);
        }
        return candidate;
    }

    /**
     * Khoảng nghỉ chính giữa ca (nghỉ trưa) — mốc chia buổi sáng và buổi chiều.
     *
     * <p>Nếu ca không khai báo break nào, trả về một khoảng rỗng đặt tại điểm giữa ca.
     */
    public TimeRange mainBreak(LocalDate workDate, ZoneId zone) {
        List<TimeRange> ranges = unpaidBreakRanges(workDate, zone);
        TimeRange longest = null;
        for (TimeRange r : ranges) {
            if (longest == null || r.minutes() > longest.minutes()) {
                longest = r;
            }
        }
        if (longest != null) {
            return longest;
        }
        java.time.Instant mid = expectedIn(workDate, zone)
                .plusSeconds((standardWorkMinutes / 2L) * 60L);
        return new TimeRange(mid, mid);
    }

    /**
     * Tổng phút nghỉ không hưởng lương phải trừ khỏi phần thời gian đã làm.
     *
     * <p>Ưu tiên dùng các dòng {@code att.shift_break} khai báo rõ ràng. Nếu ca không khai báo
     * break chi tiết, lùi về trừ phẳng {@code breakMinutes} nhưng không để công âm.
     */
    public long unpaidBreakMinutes(List<TimeRange> workedRanges, LocalDate workDate, ZoneId zone) {
        List<TimeRange> breakRanges = unpaidBreakRanges(workDate, zone);
        if (!breakRanges.isEmpty()) {
            long total = 0;
            for (TimeRange br : breakRanges) {
                total += TimeRange.totalOverlapMinutes(workedRanges, br);
            }
            return total;
        }
        long worked = TimeRange.totalMinutes(workedRanges);
        return worked >= breakMinutes ? breakMinutes : 0;
    }

    /** Ca mặc định 08:00–17:00 nghỉ trưa 1 tiếng, dùng cho test và cấu hình khởi tạo. */
    public static ShiftSpec officeDefault() {
        return new ShiftSpec(
                1L, "HC",
                LocalTime.of(8, 0), LocalTime.of(17, 0), false,
                60, 480,
                5, 5,
                180, 240, 240, 300,
                180, 420,
                false, true, 30, true,
                List.of(new BreakSpec(LocalTime.of(12, 0), LocalTime.of(13, 0), false)));
    }
}
