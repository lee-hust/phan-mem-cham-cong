package vn.cty.chamcong.domain.calc;

import java.time.Instant;

/**
 * Một lần chấm công hợp lệ — bản chiếu của {@code att.raw_punch} đã lọc {@code is_valid = true}.
 *
 * @param id      khoá của raw_punch, dùng để ghi vết vào attendance_daily_punch
 * @param time    thời điểm chấm
 * @param source  nguồn: DEVICE / MOBILE / WEB_QR / IMPORT / ADMIN / API
 */
public record PunchRecord(long id, Instant time, String source) implements Comparable<PunchRecord> {

    public static PunchRecord of(long id, Instant time) {
        return new PunchRecord(id, time, "DEVICE");
    }

    @Override
    public int compareTo(PunchRecord o) {
        int c = time.compareTo(o.time);
        return c != 0 ? c : Long.compare(id, o.id);
    }
}
