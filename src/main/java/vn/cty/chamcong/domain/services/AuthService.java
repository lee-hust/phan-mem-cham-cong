package vn.cty.chamcong.domain.services;

import vn.cty.chamcong.app.dtos.LoginDto;
import vn.cty.chamcong.app.response.TokenResponse;
import vn.cty.chamcong.config.security.AppUserPrincipal;
import vn.cty.chamcong.domain.entities.AppUser;

/** Đăng nhập, làm mới và thu hồi phiên. */
public interface AuthService {

  TokenResponse login(LoginDto loginDto, String ipAddress);

  TokenResponse refresh(String rawRefreshToken, String ipAddress);

  void logout(String rawRefreshToken);

  void logoutAllSessions(Long userId);

  AppUserPrincipal buildPrincipal(AppUser user);
}
