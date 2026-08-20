package vn.cty.chamcong.domain.repositories;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Một ngày nghỉ đã duyệt, gộp sẵn loại nghỉ từ đơn cha.
 *
 * <p>Dùng projection thay vì nạp cả đồ thị entity: engine tính công chỉ cần đúng sáu trường này,
 * và job tính công gọi truy vấn này hàng chục nghìn lần mỗi đêm.
 */
public record ApprovedLeaveDayView(Long requestId,
                                   Long leaveTypeId,
                                   LocalDate leaveDate,
                                   String session,
                                   BigDecimal dayFraction,
                                   Integer leaveMinutes) {
}
