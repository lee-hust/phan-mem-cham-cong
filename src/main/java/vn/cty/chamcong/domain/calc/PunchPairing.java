package vn.cty.chamcong.domain.calc;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import vn.cty.chamcong.domain.enums.PairStrategy;
import vn.cty.chamcong.domain.enums.PunchRole;

/**
 * Lọc trùng và ghép cặp punch vào - ra. Xem CLAUDE.md mục 3.1.
 *
 * <p>Lớp này thuần hàm: không có trạng thái, không đọc DB.
 */
public final class PunchPairing {

    private PunchPairing() {
    }

    /**
     * Kết quả ghép cặp.
     *
     * @param checkIn       giờ vào đầu tiên, null nếu không xác định được
     * @param checkOut      giờ ra cuối cùng, null nếu không xác định được
     * @param workedRanges  các khoảng đã làm việc (1 khoảng với FIRST_LAST, nhiều khoảng với PAIRWISE)
     * @param usages        vết sử dụng từng punch
     * @param consideredCount số punch còn lại sau khi lọc trùng
     */
    public record Result(Instant checkIn,
                         Instant checkOut,
                         List<TimeRange> workedRanges,
                         List<PunchUsage> usages,
                         int consideredCount) {

        public boolean hasPair() {
            return checkIn != null && checkOut != null && checkOut.isAfter(checkIn);
        }
    }

    /**
     * Bỏ các punch cách punch trước đó ít hơn {@code windowSeconds} giây.
     * Punch bị bỏ vẫn được ghi vết với vai trò IGNORED ở bước sau.
     */
    public static List<PunchRecord> dedupe(List<PunchRecord> punches, int windowSeconds) {
        List<PunchRecord> sorted = new ArrayList<>(punches);
        Collections.sort(sorted);
        List<PunchRecord> kept = new ArrayList<>();
        Instant last = null;
        for (PunchRecord p : sorted) {
            if (last != null && Duration.between(last, p.time()).getSeconds() < windowSeconds) {
                continue;
            }
            kept.add(p);
            last = p.time();
        }
        return kept;
    }

    /** Giữ lại các punch nằm trong cửa sổ nhận punch của ca. */
    public static List<PunchRecord> filterWindow(List<PunchRecord> punches, TimeRange window) {
        if (window == null) {
            return new ArrayList<>(punches);
        }
        List<PunchRecord> kept = new ArrayList<>();
        for (PunchRecord p : punches) {
            if (!p.time().isBefore(window.from()) && !p.time().isAfter(window.to())) {
                kept.add(p);
            }
        }
        return kept;
    }

    /** Ghép cặp theo chiến lược cấu hình. */
    public static Result pair(List<PunchRecord> punches, PairStrategy strategy) {
        List<PunchRecord> sorted = new ArrayList<>(punches);
        Collections.sort(sorted);

        if (sorted.isEmpty()) {
            return new Result(null, null, List.of(), List.of(), 0);
        }
        if (sorted.size() == 1) {
            PunchRecord only = sorted.get(0);
            List<PunchUsage> usages = List.of(new PunchUsage(only.id(), only.time(), PunchRole.CHECK_IN, 1));
            return new Result(only.time(), null, List.of(), usages, 1);
        }
        return strategy == PairStrategy.PAIRWISE ? pairwise(sorted) : firstLast(sorted);
    }

    private static Result firstLast(List<PunchRecord> sorted) {
        PunchRecord first = sorted.get(0);
        PunchRecord last = sorted.get(sorted.size() - 1);
        List<PunchUsage> usages = new ArrayList<>();
        usages.add(new PunchUsage(first.id(), first.time(), PunchRole.CHECK_IN, 1));
        for (int i = 1; i < sorted.size() - 1; i++) {
            PunchRecord p = sorted.get(i);
            usages.add(new PunchUsage(p.id(), p.time(), PunchRole.IGNORED, i + 1));
        }
        usages.add(new PunchUsage(last.id(), last.time(), PunchRole.CHECK_OUT, sorted.size()));
        return new Result(first.time(), last.time(),
                List.of(new TimeRange(first.time(), last.time())), usages, sorted.size());
    }

    private static Result pairwise(List<PunchRecord> sorted) {
        List<TimeRange> ranges = new ArrayList<>();
        List<PunchUsage> usages = new ArrayList<>();
        int i = 0;
        int order = 1;
        while (i + 1 < sorted.size()) {
            PunchRecord in = sorted.get(i);
            PunchRecord out = sorted.get(i + 1);
            ranges.add(new TimeRange(in.time(), out.time()));
            usages.add(new PunchUsage(in.id(), in.time(),
                    order == 1 ? PunchRole.CHECK_IN : PunchRole.BREAK_IN, order++));
            usages.add(new PunchUsage(out.id(), out.time(), PunchRole.BREAK_OUT, order++));
            i += 2;
        }
        // Punch lẻ cuối cùng không có cặp
        if (i < sorted.size()) {
            PunchRecord odd = sorted.get(i);
            usages.add(new PunchUsage(odd.id(), odd.time(), PunchRole.IGNORED, order));
        }
        if (!usages.isEmpty()) {
            PunchUsage lastPaired = null;
            for (PunchUsage u : usages) {
                if (u.role() == PunchRole.BREAK_OUT) {
                    lastPaired = u;
                }
            }
            if (lastPaired != null) {
                usages.set(usages.indexOf(lastPaired),
                        new PunchUsage(lastPaired.punchId(), lastPaired.time(),
                                PunchRole.CHECK_OUT, lastPaired.sortOrder()));
            }
        }
        Instant checkIn = ranges.isEmpty() ? sorted.get(0).time() : ranges.get(0).from();
        Instant checkOut = ranges.isEmpty() ? null : ranges.get(ranges.size() - 1).to();
        return new Result(checkIn, checkOut, ranges, usages, sorted.size());
    }
}
