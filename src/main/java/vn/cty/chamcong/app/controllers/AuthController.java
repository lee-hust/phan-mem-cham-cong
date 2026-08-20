package vn.cty.chamcong.app.controllers;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import vn.cty.chamcong.app.dtos.LoginDto;
import vn.cty.chamcong.app.dtos.RefreshTokenDto;
import vn.cty.chamcong.app.response.CurrentUserResponse;
import vn.cty.chamcong.app.response.TokenResponse;
import vn.cty.chamcong.config.security.AppUserPrincipal;
import vn.cty.chamcong.config.security.SecurityUtils;
import vn.cty.chamcong.domain.services.AuthService;

/** Đăng nhập và quản lý phiên. */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/auth")
@Tag(name = "Xác thực", description = "Đăng nhập, làm mới token, đăng xuất")
public class AuthController {

  private final AuthService authService;

  @PostMapping("/login")
  @SecurityRequirements
  @Operation(summary = "Đăng nhập bằng tên đăng nhập và mật khẩu")
  public TokenResponse login(
      @RequestBody @Valid LoginDto loginDto, HttpServletRequest servletRequest) {
    return authService.login(loginDto, clientIp(servletRequest));
  }

  @PostMapping("/refresh")
  @SecurityRequirements
  @Operation(summary = "Cấp access token mới từ refresh token")
  public TokenResponse refresh(
      @RequestBody @Valid RefreshTokenDto refreshTokenDto, HttpServletRequest servletRequest) {
    return authService.refresh(refreshTokenDto.getRefreshToken(), clientIp(servletRequest));
  }

  @PostMapping("/logout")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(summary = "Thu hồi refresh token của phiên hiện tại")
  public void logout(@RequestBody @Valid RefreshTokenDto refreshTokenDto) {
    authService.logout(refreshTokenDto.getRefreshToken());
  }

  @PostMapping("/logout-all")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(summary = "Thu hồi toàn bộ phiên đăng nhập của tài khoản")
  public void logoutAll() {
    authService.logoutAllSessions(SecurityUtils.requirePrincipal().getUserId());
  }

  @GetMapping("/me")
  @Operation(summary = "Thông tin và quyền của người dùng đang đăng nhập")
  public CurrentUserResponse getCurrentUser() {
    AppUserPrincipal principal = SecurityUtils.requirePrincipal();
    List<String> roles =
        principal.getAuthorityCodes().stream()
            .filter(a -> a.startsWith("ROLE_"))
            .sorted()
            .toList();
    List<String> permissions =
        principal.getAuthorityCodes().stream()
            .filter(a -> !a.startsWith("ROLE_"))
            .sorted()
            .toList();

    return new CurrentUserResponse(
        principal.getUserId(),
        principal.getUsername(),
        principal.getUsername(),
        principal.getEmployeeId(),
        principal.getDepartmentId(),
        principal.getBranchId(),
        principal.getDataScope().name(),
        roles,
        permissions);
  }

  /** Lấy IP thật khi ứng dụng chạy sau reverse proxy. */
  private String clientIp(HttpServletRequest request) {
    String forwarded = request.getHeader("X-Forwarded-For");
    if (forwarded != null && !forwarded.isBlank()) {
      return forwarded.split(",")[0].trim();
    }
    return request.getRemoteAddr();
  }
}
