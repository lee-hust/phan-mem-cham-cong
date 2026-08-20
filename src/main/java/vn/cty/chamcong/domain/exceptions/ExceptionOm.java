package vn.cty.chamcong.domain.exceptions;

import org.springframework.http.HttpStatus;

/**
 * Ngoại lệ nghiệp vụ chuẩn của hệ thống.
 *
 * <p>Thay thế {@code BusinessException} cũ. Chữ ký {@code (HttpStatus, BaseErrorMessage)} giữ
 * đúng như demo-service; hai constructor còn lại là phần mở rộng để không mất thông điệp chi
 * tiết mà mã cũ đang truyền vào.
 */
public class ExceptionOm extends RuntimeException {

  private final HttpStatus status;
  private final BaseErrorMessage errorMessage;

  public ExceptionOm(HttpStatus status, BaseErrorMessage errorMessage) {
    super(errorMessage.val());
    this.status = status;
    this.errorMessage = errorMessage;
  }

  public ExceptionOm(HttpStatus status, BaseErrorMessage errorMessage, String detail) {
    super(detail);
    this.status = status;
    this.errorMessage = errorMessage;
  }

  /** Dùng mã HTTP đã khai báo sẵn trong {@link ErrorMessageOm}. */
  public ExceptionOm(ErrorMessageOm errorMessage) {
    this(errorMessage.status(), errorMessage);
  }

  /** Dùng mã HTTP đã khai báo sẵn, kèm thông điệp chi tiết cho người dùng. */
  public ExceptionOm(ErrorMessageOm errorMessage, String detail) {
    this(errorMessage.status(), errorMessage, detail);
  }

  public HttpStatus getStatus() {
    return status;
  }

  public BaseErrorMessage getErrorMessage() {
    return errorMessage;
  }
}
