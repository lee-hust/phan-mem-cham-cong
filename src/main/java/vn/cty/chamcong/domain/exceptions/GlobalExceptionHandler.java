package vn.cty.chamcong.domain.exceptions;

import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Chuyển mọi ngoại lệ thành Problem Detail (RFC 7807) thống nhất.
 *
 * <p>Nguyên tắc: chỉ log stack trace cho lỗi hệ thống (5xx). Lỗi nghiệp vụ (4xx) là hành vi
 * bình thường của ứng dụng, chỉ log ở mức DEBUG để không làm nhiễu cảnh báo vận hành.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

  private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

  @ExceptionHandler(ExceptionOm.class)
  public ProblemDetail handleBusiness(ExceptionOm ex, HttpServletRequest request) {
    log.debug(
        "Lỗi nghiệp vụ {} tại {}: {}",
        ex.getErrorMessage(), request.getRequestURI(), ex.getMessage());
    String slug =
        ex.getErrorMessage() instanceof ErrorMessageOm code ? code.slug() : "business-error";
    String name =
        ex.getErrorMessage() instanceof ErrorMessageOm code ? code.name() : "BUSINESS_ERROR";
    return build(
        ex.getStatus(), name, ex.getErrorMessage().val(), ex.getMessage(), slug, request);
  }

  @ExceptionHandler(AttendanceLockedException.class)
  public ProblemDetail handleLocked(AttendanceLockedException ex, HttpServletRequest request) {
    return build(
        HttpStatus.CONFLICT,
        ErrorMessageOm.PERIOD_LOCKED.name(),
        ErrorMessageOm.PERIOD_LOCKED.val(),
        ex.getMessage(),
        ErrorMessageOm.PERIOD_LOCKED.slug(),
        request);
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ProblemDetail handleValidation(
      MethodArgumentNotValidException ex, HttpServletRequest request) {
    Map<String, String> fieldErrors = new LinkedHashMap<>();
    ex.getBindingResult()
        .getFieldErrors()
        .forEach(e -> fieldErrors.putIfAbsent(e.getField(), e.getDefaultMessage()));

    ProblemDetail problem =
        build(
            HttpStatus.UNPROCESSABLE_ENTITY,
            ErrorMessageOm.VALIDATION_FAILED.name(),
            "Dữ liệu không hợp lệ",
            "Có %d trường không hợp lệ".formatted(fieldErrors.size()),
            ErrorMessageOm.VALIDATION_FAILED.slug(),
            request);
    problem.setProperty("fieldErrors", fieldErrors);
    return problem;
  }

  @ExceptionHandler(OptimisticLockingFailureException.class)
  public ProblemDetail handleOptimisticLock(
      OptimisticLockingFailureException ex, HttpServletRequest request) {
    return simple(ErrorMessageOm.CONCURRENT_UPDATE, request);
  }

  @ExceptionHandler(AccessDeniedException.class)
  public ProblemDetail handleAccessDenied(AccessDeniedException ex, HttpServletRequest request) {
    return simple(ErrorMessageOm.ACCESS_DENIED, request);
  }

  @ExceptionHandler(AuthenticationException.class)
  public ProblemDetail handleAuthentication(
      AuthenticationException ex, HttpServletRequest request) {
    return simple(ErrorMessageOm.INVALID_CREDENTIALS, request);
  }


  @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
  public ProblemDetail handleMethodNotSupported(
      HttpRequestMethodNotSupportedException ex, HttpServletRequest request) {
    log.debug("Method khong ho tro tai {}: {}", request.getRequestURI(), ex.getMessage());
    return build(HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED",
        "Phuong thuc HTTP khong ho tro", ex.getMessage(), "method-not-allowed", request);
  }

  @ExceptionHandler(NoResourceFoundException.class)
  public ProblemDetail handleNotFound(NoResourceFoundException ex, HttpServletRequest request) {
    return build(HttpStatus.NOT_FOUND, ErrorMessageOm.NOT_FOUND.name(),
        ErrorMessageOm.NOT_FOUND.val(), "Khong tim thay endpoint " + request.getRequestURI(),
        ErrorMessageOm.NOT_FOUND.slug(), request);
  }

  @ExceptionHandler(HttpMessageNotReadableException.class)
  public ProblemDetail handleUnreadable(
      HttpMessageNotReadableException ex, HttpServletRequest request) {
    log.debug("Body khong doc duoc tai {}: {}", request.getRequestURI(), ex.getMessage());
    return build(HttpStatus.BAD_REQUEST, ErrorMessageOm.VALIDATION_FAILED.name(),
        "Du lieu khong hop le", "Body JSON khong doc duoc hoac sai kieu",
        ErrorMessageOm.VALIDATION_FAILED.slug(), request);
  }

  @ExceptionHandler(MissingServletRequestParameterException.class)
  public ProblemDetail handleMissingParam(
      MissingServletRequestParameterException ex, HttpServletRequest request) {
    return build(HttpStatus.BAD_REQUEST, ErrorMessageOm.VALIDATION_FAILED.name(),
        "Du lieu khong hop le", "Thieu tham so bat buoc: " + ex.getParameterName(),
        ErrorMessageOm.VALIDATION_FAILED.slug(), request);
  }

  @ExceptionHandler(MethodArgumentTypeMismatchException.class)
  public ProblemDetail handleTypeMismatch(
      MethodArgumentTypeMismatchException ex, HttpServletRequest request) {
    return build(HttpStatus.BAD_REQUEST, ErrorMessageOm.VALIDATION_FAILED.name(),
        "Du lieu khong hop le", "Tham so '" + ex.getName() + "' khong dung kieu",
        ErrorMessageOm.VALIDATION_FAILED.slug(), request);
  }

  @ExceptionHandler(Exception.class)
  public ProblemDetail handleUnexpected(Exception ex, HttpServletRequest request) {
    log.error("Lỗi hệ thống tại {}", request.getRequestURI(), ex);
    return build(
        HttpStatus.INTERNAL_SERVER_ERROR,
        "INTERNAL_ERROR",
        "Lỗi hệ thống",
        "Đã xảy ra lỗi không mong muốn. Vui lòng liên hệ quản trị viên.",
        "internal-error",
        request);
  }

  private ProblemDetail simple(ErrorMessageOm code, HttpServletRequest request) {
    return build(code.status(), code.name(), code.val(), code.val(), code.slug(), request);
  }

  private ProblemDetail build(
      HttpStatus status,
      String errorCode,
      String title,
      String detail,
      String slug,
      HttpServletRequest request) {
    ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
    problem.setType(URI.create("/errors/" + slug));
    problem.setTitle(title);
    problem.setInstance(URI.create(request.getRequestURI()));
    problem.setProperty("errorCode", errorCode);
    problem.setProperty("timestamp", OffsetDateTime.now());
    return problem;
  }
}
