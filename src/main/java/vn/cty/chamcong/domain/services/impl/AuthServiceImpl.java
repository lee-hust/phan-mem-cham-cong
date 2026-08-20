package vn.cty.chamcong.domain.services.impl;

import java.time.OffsetDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.cty.chamcong.app.dtos.LoginDto;
import vn.cty.chamcong.app.response.TokenResponse;
import vn.cty.chamcong.config.AppProperties;
import vn.cty.chamcong.config.security.AppUserPrincipal;
import vn.cty.chamcong.domain.entities.AppUser;
import vn.cty.chamcong.domain.entities.Department;
import vn.cty.chamcong.domain.entities.Employee;
import vn.cty.chamcong.domain.entities.Permission;
import vn.cty.chamcong.domain.entities.RefreshToken;
import vn.cty.chamcong.domain.entities.Role;
import vn.cty.chamcong.domain.enums.DataScope;
import vn.cty.chamcong.domain.exceptions.ErrorMessageOm;
import vn.cty.chamcong.domain.exceptions.ExceptionOm;
import vn.cty.chamcong.domain.repositories.AppUserRepository;
import vn.cty.chamcong.domain.repositories.DepartmentRepository;
import vn.cty.chamcong.domain.repositories.RefreshTokenRepository;
import vn.cty.chamcong.domain.services.AuthService;
import vn.cty.chamcong.domain.services.JwtService;

/**
 * Đăng nhập, làm mới và thu hồi phiên.
 *
 * <p>Access token là JWT không trạng thái. Refresh token chỉ được lưu dưới dạng băm SHA-256 và
 * bị xoay vòng mỗi lần dùng, nên một token bị lộ chỉ dùng được đúng một lần và lần dùng thứ hai
 * sẽ lộ diện ngay.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

  private final AppUserRepository userRepository;
  private final RefreshTokenRepository refreshTokenRepository;
  private final DepartmentRepository departmentRepository;
  private final PasswordEncoder passwordEncoder;
  private final JwtService jwtService;
  private final AppProperties properties;

  @Override
  @Transactional
  public TokenResponse login(LoginDto loginDto, String ipAddress) {
    AppUser user =
        userRepository
            .findByUsername(loginDto.getUsername())
            .orElseThrow(() -> new ExceptionOm(ErrorMessageOm.INVALID_CREDENTIALS));

    if (user.isCurrentlyLocked()) {
      throw new ExceptionOm(
          ErrorMessageOm.ACCOUNT_LOCKED,
          "Tài khoản đang bị khoá tới %s".formatted(user.getLockedUntil()));
    }
    if (!user.isActive()) {
      throw new ExceptionOm(ErrorMessageOm.ACCOUNT_DISABLED);
    }
    if (!passwordEncoder.matches(loginDto.getPassword(), user.getPasswordHash())) {
      registerFailedAttempt(user);
      throw new ExceptionOm(ErrorMessageOm.INVALID_CREDENTIALS);
    }

    user.setFailedAttempts((short) 0);
    user.setLockedUntil(null);
    user.setLastLoginAt(OffsetDateTime.now());
    userRepository.save(user);

    AppUserPrincipal principal = buildPrincipal(user);
    return issueTokens(user, principal, loginDto.getDeviceInfo(), ipAddress);
  }

  @Override
  @Transactional
  public TokenResponse refresh(String rawRefreshToken, String ipAddress) {
    String hash = jwtService.hashRefreshToken(rawRefreshToken);
    RefreshToken stored =
        refreshTokenRepository
            .findByTokenHash(hash)
            .orElseThrow(() -> new ExceptionOm(ErrorMessageOm.TOKEN_INVALID));

    if (!stored.isUsable()) {
      // Token đã thu hồi mà vẫn được dùng: nhiều khả năng bị đánh cắp, huỷ toàn bộ phiên.
      log.warn("Refresh token đã thu hồi được sử dụng lại cho user {}", stored.getUserId());
      refreshTokenRepository.revokeAllForUser(stored.getUserId(), OffsetDateTime.now());
      throw new ExceptionOm(ErrorMessageOm.TOKEN_EXPIRED);
    }

    AppUser user =
        userRepository
            .findById(stored.getUserId())
            .orElseThrow(() -> new ExceptionOm(ErrorMessageOm.TOKEN_INVALID));
    if (!user.isActive() || user.isCurrentlyLocked()) {
      throw new ExceptionOm(ErrorMessageOm.ACCOUNT_DISABLED);
    }

    stored.setRevokedAt(OffsetDateTime.now());
    refreshTokenRepository.save(stored);

    AppUserPrincipal principal = buildPrincipal(user);
    return issueTokens(user, principal, stored.getDeviceInfo(), ipAddress);
  }

  @Override
  @Transactional
  public void logout(String rawRefreshToken) {
    refreshTokenRepository
        .findByTokenHash(jwtService.hashRefreshToken(rawRefreshToken))
        .ifPresent(
            token -> {
              token.setRevokedAt(OffsetDateTime.now());
              refreshTokenRepository.save(token);
            });
  }

  @Override
  @Transactional
  public void logoutAllSessions(Long userId) {
    refreshTokenRepository.revokeAllForUser(userId, OffsetDateTime.now());
  }

  /** Dựng principal đầy đủ quyền và phạm vi dữ liệu từ hồ sơ người dùng. */
  @Override
  @Transactional(readOnly = true)
  public AppUserPrincipal buildPrincipal(AppUser user) {
    Set<String> authorities = new LinkedHashSet<>();
    DataScope scope = DataScope.SELF;

    for (Role role : user.getRoles()) {
      if (!role.isActive()) {
        continue;
      }
      authorities.add(role.getCode());
      scope = scope.widest(role.getDataScope());
      for (Permission permission : role.getPermissions()) {
        authorities.add(permission.getCode());
      }
    }

    Employee employee = user.getEmployee();
    Long employeeId = employee != null ? employee.getId() : null;
    Long departmentId = employee != null ? employee.getDepartmentId() : null;
    Long branchId = employee != null ? employee.getBranchId() : null;

    String departmentPath = null;
    if (departmentId != null) {
      departmentPath =
          departmentRepository.findById(departmentId).map(Department::childPath).orElse(null);
    }

    return new AppUserPrincipal(
        user.getId(),
        user.getUsername(),
        user.getPasswordHash(),
        employeeId,
        departmentId,
        departmentPath,
        branchId,
        scope,
        authorities,
        user.isActive(),
        !user.isCurrentlyLocked());
  }

  private TokenResponse issueTokens(
      AppUser user, AppUserPrincipal principal, String deviceInfo, String ipAddress) {
    String accessToken = jwtService.issueAccessToken(principal);
    String rawRefresh = jwtService.generateRefreshToken();

    RefreshToken entity = new RefreshToken();
    entity.setUserId(user.getId());
    entity.setTokenHash(jwtService.hashRefreshToken(rawRefresh));
    entity.setIssuedAt(OffsetDateTime.now());
    entity.setExpiresAt(OffsetDateTime.now().plus(jwtService.refreshTokenTtl()));
    entity.setDeviceInfo(deviceInfo);
    entity.setIpAddress(ipAddress);
    refreshTokenRepository.save(entity);

    List<String> roles = principal.getRoles();
    return new TokenResponse(
        accessToken,
        rawRefresh,
        "Bearer",
        properties.getJwt().getAccessTokenMinutes() * 60L,
        user.getId(),
        principal.getEmployeeId(),
        user.getDisplayName(),
        roles,
        user.isMustChangePassword());
  }

  /** Tăng số lần đăng nhập sai và khoá tài khoản khi vượt ngưỡng cấu hình. */
  private void registerFailedAttempt(AppUser user) {
    short attempts = (short) (user.getFailedAttempts() + 1);
    user.setFailedAttempts(attempts);
    if (attempts >= properties.getSecurity().getMaxFailedLogin()) {
      user.setLockedUntil(
          OffsetDateTime.now().plusMinutes(properties.getSecurity().getLockMinutes()));
      user.setFailedAttempts((short) 0);
      log.warn(
          "Khoá tài khoản {} sau {} lần đăng nhập sai",
          user.getUsername(), properties.getSecurity().getMaxFailedLogin());
    }
    userRepository.save(user);
  }
}
