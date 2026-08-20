package vn.cty.chamcong.domain.calc;

import java.time.Instant;

/**
 * Đơn giải trình / bổ sung công đã duyệt — ghi đè giờ vào-ra thực tế.
 * Bản chiếu của {@code att.adjustment_request} trạng thái APPROVED.
 *
 * <p>Chỉ ghi đè mốc nào khác null; mốc null giữ nguyên giá trị suy ra từ punch.
 */
public record AdjustmentOverride(long requestId, Instant checkIn, Instant checkOut) {

    public boolean hasCheckIn() {
        return checkIn != null;
    }

    public boolean hasCheckOut() {
        return checkOut != null;
    }
}
