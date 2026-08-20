package vn.cty.chamcong.domain.calc;

/**
 * Đơn tăng ca đã duyệt cho một ngày — bản chiếu của {@code att.overtime_request} trạng thái APPROVED.
 *
 * @param requestId       id đơn, ghi vào attendance_daily.applied_overtime_id
 * @param approvedMinutes số phút được duyệt
 */
public record OvertimeApproval(long requestId, int approvedMinutes) {

    public static OvertimeApproval of(long requestId, int approvedMinutes) {
        return new OvertimeApproval(requestId, approvedMinutes);
    }
}
