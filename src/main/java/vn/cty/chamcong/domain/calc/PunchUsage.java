package vn.cty.chamcong.domain.calc;

import java.time.Instant;
import vn.cty.chamcong.domain.enums.PunchRole;

/**
 * Ghi vết punch nào được dùng làm gì khi tính công.
 * Phục vụ màn hình "giải thích cách tính" khi nhân viên thắc mắc.
 */
public record PunchUsage(long punchId, Instant time, PunchRole role, int sortOrder) {
}
