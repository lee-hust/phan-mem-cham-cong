package vn.cty.chamcong.domain.services;

import java.time.Duration;
import vn.cty.chamcong.config.security.AppUserPrincipal;

/** Phát hành và kiểm tra JWT, sinh và băm refresh token. */
public interface JwtService {

  String issueAccessToken(AppUserPrincipal principal);

  String generateRefreshToken();

  String hashRefreshToken(String rawToken);

  AppUserPrincipal parse(String token);

  Duration refreshTokenTtl();
}
