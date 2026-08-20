package vn.cty.chamcong.domain.services.impl;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.HexFormat;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.stereotype.Service;
import vn.cty.chamcong.config.AppProperties;
import vn.cty.chamcong.config.security.AppUserPrincipal;
import vn.cty.chamcong.domain.enums.DataScope;
import vn.cty.chamcong.domain.exceptions.ErrorMessageOm;
import vn.cty.chamcong.domain.exceptions.ExceptionOm;
import vn.cty.chamcong.domain.services.JwtService;

/**
 * Phát hành và kiểm tra JWT.
 *
 * <p>Access token mang theo phạm vi dữ liệu và phòng ban của người dùng để bộ lọc dữ liệu
 * không phải truy vấn lại database ở mỗi request. Refresh token chỉ là chuỗi ngẫu nhiên;
 * bản băm của nó được lưu ở {@code sys.refresh_token} nên có thể thu hồi bất cứ lúc nào.
 */
@Service
public class JwtServiceImpl implements JwtService {

  private static final String CLAIM_USER_ID = "uid";
  private static final String CLAIM_EMPLOYEE_ID = "eid";
  private static final String CLAIM_DEPARTMENT_ID = "did";
  private static final String CLAIM_DEPARTMENT_PATH = "dpath";
  private static final String CLAIM_BRANCH_ID = "bid";
  private static final String CLAIM_SCOPE = "scope";
  private static final String CLAIM_AUTHORITIES = "auth";

  private final AppProperties properties;
  private final SecretKey key;

  public JwtServiceImpl(AppProperties properties) {
    this.properties = properties;
    String secret = properties.getJwt().getSecret();
    if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
      throw new IllegalStateException(
          "app.jwt.secret phải có ít nhất 32 ký tự - đặt qua biến môi trường JWT_SECRET");
    }
    this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
  }

  @Override
  public String issueAccessToken(AppUserPrincipal principal) {
    Instant now = Instant.now();
    Instant expiry = now.plus(Duration.ofMinutes(properties.getJwt().getAccessTokenMinutes()));

    return Jwts.builder()
        .issuer(properties.getJwt().getIssuer())
        .subject(principal.getUsername())
        .id(UUID.randomUUID().toString())
        .issuedAt(Date.from(now))
        .expiration(Date.from(expiry))
        .claims(
            Map.of(
                CLAIM_USER_ID, principal.getUserId(),
                CLAIM_EMPLOYEE_ID,
                    principal.getEmployeeId() == null ? 0L : principal.getEmployeeId(),
                CLAIM_DEPARTMENT_ID,
                    principal.getDepartmentId() == null ? 0L : principal.getDepartmentId(),
                CLAIM_DEPARTMENT_PATH,
                    principal.getDepartmentPath() == null ? "" : principal.getDepartmentPath(),
                CLAIM_BRANCH_ID, principal.getBranchId() == null ? 0L : principal.getBranchId(),
                CLAIM_SCOPE, principal.getDataScope().name(),
                CLAIM_AUTHORITIES, String.join(",", principal.getAuthorityCodes())))
        .signWith(key)
        .compact();
  }

  /** Chuỗi ngẫu nhiên làm refresh token; chỉ bản băm được lưu xuống database. */
  @Override
  public String generateRefreshToken() {
    return UUID.randomUUID().toString().replace("-", "")
        + UUID.randomUUID().toString().replace("-", "");
  }

  @Override
  public String hashRefreshToken(String rawToken) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      return HexFormat.of().formatHex(digest.digest(rawToken.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("JVM không hỗ trợ SHA-256", e);
    }
  }

  @Override
  public AppUserPrincipal parse(String token) {
    try {
      Claims claims =
          Jwts.parser()
              .verifyWith(key)
              .requireIssuer(properties.getJwt().getIssuer())
              .build()
              .parseSignedClaims(token)
              .getPayload();

      String authorities = claims.get(CLAIM_AUTHORITIES, String.class);
      Set<String> authoritySet =
          (authorities == null || authorities.isBlank())
              ? Set.of()
              : Set.of(authorities.split(","));

      return new AppUserPrincipal(
          claims.get(CLAIM_USER_ID, Long.class),
          claims.getSubject(),
          null,
          nullIfZero(claims.get(CLAIM_EMPLOYEE_ID, Long.class)),
          nullIfZero(claims.get(CLAIM_DEPARTMENT_ID, Long.class)),
          claims.get(CLAIM_DEPARTMENT_PATH, String.class),
          nullIfZero(claims.get(CLAIM_BRANCH_ID, Long.class)),
          DataScope.valueOf(claims.get(CLAIM_SCOPE, String.class)),
          authoritySet,
          true,
          true);
    } catch (io.jsonwebtoken.ExpiredJwtException e) {
      throw new ExceptionOm(ErrorMessageOm.TOKEN_EXPIRED);
    } catch (JwtException | IllegalArgumentException e) {
      throw new ExceptionOm(ErrorMessageOm.TOKEN_INVALID);
    }
  }

  @Override
  public Duration refreshTokenTtl() {
    return Duration.ofDays(properties.getJwt().getRefreshTokenDays());
  }

  private static Long nullIfZero(Long value) {
    return value == null || value == 0L ? null : value;
  }
}
