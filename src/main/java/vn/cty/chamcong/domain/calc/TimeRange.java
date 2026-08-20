package vn.cty.chamcong.domain.calc;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Khoảng thời gian nửa mở [from, to). Bất biến.
 *
 * <p>Toàn bộ phép tính công quy về phép giao / hiệu của các khoảng như thế này,
 * nhờ vậy ca đêm, nghỉ giữa ca và OT dùng chung một bộ công thức.
 *
 * <p>Số phút luôn được <b>làm tròn xuống</b> (bỏ phần giây) — xem CLAUDE.md mục 3.2.
 */
public record TimeRange(Instant from, Instant to) implements Comparable<TimeRange> {

    public TimeRange {
        Objects.requireNonNull(from, "from không được null");
        Objects.requireNonNull(to, "to không được null");
    }

    public static TimeRange of(Instant from, Instant to) {
        return new TimeRange(from, to);
    }

    public boolean isEmpty() {
        return !to.isAfter(from);
    }

    /** Số phút của khoảng, bỏ phần giây lẻ. */
    public long minutes() {
        return isEmpty() ? 0L : Duration.between(from, to).toMinutes();
    }

    public long seconds() {
        return isEmpty() ? 0L : Duration.between(from, to).getSeconds();
    }

    public boolean contains(Instant t) {
        return !t.isBefore(from) && t.isBefore(to);
    }

    /** Phần giao với khoảng khác, null nếu không giao nhau. */
    public TimeRange intersect(TimeRange other) {
        if (other == null || isEmpty() || other.isEmpty()) {
            return null;
        }
        Instant start = from.isAfter(other.from) ? from : other.from;
        Instant end = to.isBefore(other.to) ? to : other.to;
        return end.isAfter(start) ? new TimeRange(start, end) : null;
    }

    public long overlapMinutes(TimeRange other) {
        TimeRange i = intersect(other);
        return i == null ? 0L : i.minutes();
    }

    /**
     * Phần của khoảng này nằm NGOÀI khoảng {@code other}.
     * Trả về 0, 1 hoặc 2 mảnh (trước và sau).
     */
    public List<TimeRange> subtract(TimeRange other) {
        List<TimeRange> result = new ArrayList<>(2);
        if (isEmpty()) {
            return result;
        }
        TimeRange overlap = intersect(other);
        if (overlap == null) {
            result.add(this);
            return result;
        }
        if (overlap.from.isAfter(from)) {
            result.add(new TimeRange(from, overlap.from));
        }
        if (to.isAfter(overlap.to)) {
            result.add(new TimeRange(overlap.to, to));
        }
        return result;
    }

    /** Cắt bớt khoảng còn tối đa {@code maxMinutes} phút, giữ phần đầu. */
    public TimeRange truncateToMinutes(long maxMinutes) {
        if (maxMinutes <= 0) {
            return new TimeRange(from, from);
        }
        return minutes() <= maxMinutes ? this : new TimeRange(from, from.plusSeconds(maxMinutes * 60L));
    }

    @Override
    public int compareTo(TimeRange o) {
        int c = from.compareTo(o.from);
        return c != 0 ? c : to.compareTo(o.to);
    }

    // ---------------------------------------------------------------
    // Tiện ích thao tác trên danh sách khoảng
    // ---------------------------------------------------------------

    /** Tổng số phút của một danh sách khoảng (giả định không chồng lấn). */
    public static long totalMinutes(List<TimeRange> ranges) {
        long sum = 0;
        for (TimeRange r : ranges) {
            sum += r.minutes();
        }
        return sum;
    }

    /** Tổng số phút của danh sách khoảng giao với một khoảng mốc. */
    public static long totalOverlapMinutes(List<TimeRange> ranges, TimeRange window) {
        long sum = 0;
        for (TimeRange r : ranges) {
            sum += r.overlapMinutes(window);
        }
        return sum;
    }

    /**
     * Giữ lại tối đa {@code capMinutes} phút đầu tiên (theo thứ tự thời gian) của danh sách khoảng.
     * Dùng khi cắt OT thực tế theo số phút được duyệt.
     */
    public static List<TimeRange> capTotalMinutes(List<TimeRange> ranges, long capMinutes) {
        List<TimeRange> sorted = new ArrayList<>(ranges);
        sorted.sort(TimeRange::compareTo);
        List<TimeRange> result = new ArrayList<>();
        long remaining = capMinutes;
        for (TimeRange r : sorted) {
            if (remaining <= 0) {
                break;
            }
            long m = r.minutes();
            if (m <= remaining) {
                result.add(r);
                remaining -= m;
            } else {
                result.add(r.truncateToMinutes(remaining));
                remaining = 0;
            }
        }
        return result;
    }

    @Override
    public String toString() {
        return "[" + from + " → " + to + " = " + minutes() + "']";
    }
}
