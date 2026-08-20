package vn.cty.chamcong.domain.exceptions;

import org.springframework.http.HttpStatus;

/**
 * Danh mục mã lỗi nghiệp vụ, gộp từ {@code ErrorCode} cũ.
 *
 * <p>Theo chuẩn demo-service, enum này {@code implements BaseErrorMessage} và {@link #val()}
 * trả về thông điệp. Trường {@code status} là phần giữ lại từ bản cũ — nếu bỏ đi thì mọi chỗ
 * ném lỗi phải tự nhớ mã HTTP, rất dễ trả sai mã và đổi hành vi API.
 *
 * <p>Quy ước: lỗi vi phạm luật nghiệp vụ trả 409 CONFLICT, lỗi dữ liệu đầu vào trả 400,
 * lỗi phân quyền trả 403. Xem CLAUDE.md mục 9.3.
 */
public enum ErrorMessageOm implements BaseErrorMessage {

  // --- Chung -----------------------------------------------------------
  SUCCESS(HttpStatus.OK, "Thành công"),
  VALIDATION_FAILED(HttpStatus.BAD_REQUEST, "Dữ liệu không hợp lệ"),
  NOT_FOUND(HttpStatus.NOT_FOUND, "Không tìm thấy dữ liệu"),
  ACCESS_DENIED(HttpStatus.FORBIDDEN, "Bạn không có quyền thực hiện thao tác này"),
  OUT_OF_DATA_SCOPE(HttpStatus.FORBIDDEN, "Dữ liệu nằm ngoài phạm vi bạn được phép xem"),
  CONCURRENT_UPDATE(HttpStatus.CONFLICT, "Dữ liệu vừa được người khác cập nhật, vui lòng thử lại"),

  // --- Xác thực --------------------------------------------------------
  INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "Tên đăng nhập hoặc mật khẩu không đúng"),
  ACCOUNT_LOCKED(HttpStatus.UNAUTHORIZED, "Tài khoản đang bị khoá"),
  ACCOUNT_DISABLED(HttpStatus.UNAUTHORIZED, "Tài khoản đã bị vô hiệu hoá"),
  TOKEN_INVALID(HttpStatus.UNAUTHORIZED, "Phiên đăng nhập không hợp lệ"),
  TOKEN_EXPIRED(HttpStatus.UNAUTHORIZED, "Phiên đăng nhập đã hết hạn"),

  // --- Nhân sự ---------------------------------------------------------
  EMPLOYEE_CODE_DUPLICATED(HttpStatus.CONFLICT, "Mã nhân viên đã tồn tại"),
  EMPLOYEE_NOT_FOUND(HttpStatus.NOT_FOUND, "Không tìm thấy nhân viên"),
  CONTRACT_OVERLAP(HttpStatus.CONFLICT, "Hợp đồng bị chồng thời gian với hợp đồng đang hiệu lực"),

  // --- Chấm công -------------------------------------------------------
  PUNCH_OUT_OF_GEOFENCE(HttpStatus.CONFLICT, "Vị trí chấm công nằm ngoài phạm vi cho phép"),
  PUNCH_MOCK_LOCATION(HttpStatus.CONFLICT, "Thiết bị đang bật giả lập vị trí"),
  PUNCH_LOW_ACCURACY(HttpStatus.CONFLICT, "Tín hiệu GPS quá yếu, vui lòng thử lại ngoài trời"),
  PUNCH_FUTURE_TIME(HttpStatus.BAD_REQUEST, "Thời điểm chấm công nằm ở tương lai"),
  PUNCH_UNKNOWN_ENROLL(HttpStatus.CONFLICT, "Mã chấm công chưa được gán cho nhân viên nào"),
  IMPORT_FILE_DUPLICATED(HttpStatus.CONFLICT, "File này đã được import trước đó"),

  // --- Đơn từ ----------------------------------------------------------
  LEAVE_BALANCE_EXCEEDED(HttpStatus.CONFLICT, "Số ngày phép còn lại không đủ"),
  LEAVE_OVERLAP(HttpStatus.CONFLICT, "Khoảng nghỉ bị trùng với đơn đã tạo trước đó"),
  LEAVE_ADVANCE_REQUIRED(HttpStatus.CONFLICT, "Đơn phải được gửi trước số ngày quy định"),
  LEAVE_GENDER_MISMATCH(HttpStatus.CONFLICT, "Loại nghỉ này không áp dụng cho giới tính của bạn"),
  LEAVE_EXCEED_PER_REQUEST(HttpStatus.CONFLICT, "Vượt số ngày tối đa cho một đơn"),
  ATTACHMENT_REQUIRED(HttpStatus.BAD_REQUEST, "Loại nghỉ này bắt buộc đính kèm minh chứng"),
  OT_QUOTA_EXCEEDED(HttpStatus.CONFLICT, "Vượt giới hạn giờ làm thêm theo quy định"),
  REQUEST_NOT_EDITABLE(HttpStatus.CONFLICT, "Đơn ở trạng thái hiện tại không cho phép sửa"),
  APPROVAL_TASK_NOT_PENDING(HttpStatus.CONFLICT, "Bước duyệt này đã được xử lý"),
  APPROVER_NOT_RESOLVED(HttpStatus.CONFLICT, "Không xác định được người duyệt cho đơn này"),

  // --- Bảng công và lương ----------------------------------------------
  PERIOD_LOCKED(HttpStatus.CONFLICT, "Kỳ công đã bị khoá, không thể thay đổi"),
  PERIOD_NOT_LOCKED(HttpStatus.CONFLICT, "Phải chốt kỳ công trước khi tính lương"),
  PERIOD_HAS_PENDING_REQUEST(HttpStatus.CONFLICT, "Còn đơn từ chưa được duyệt trong kỳ"),
  PAYROLL_ALREADY_PAID(HttpStatus.CONFLICT, "Kỳ lương đã chi trả, không thể tính lại"),
  TAX_CONFIG_MISSING(HttpStatus.CONFLICT, "Chưa cấu hình biểu thuế cho kỳ lương này");

  private final HttpStatus status;
  private final String val;

  ErrorMessageOm(HttpStatus status, String val) {
    this.status = status;
    this.val = val;
  }

  @Override
  public String val() {
    return val;
  }

  public HttpStatus status() {
    return status;
  }

  /** Chuyển WITH_UNDERSCORE thành with-dash để dùng làm URI trong Problem Detail. */
  public String slug() {
    return name().toLowerCase().replace('_', '-');
  }
}
