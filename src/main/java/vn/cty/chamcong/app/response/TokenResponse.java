package vn.cty.chamcong.app.response;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Cặp token trả về sau khi đăng nhập hoặc làm mới. */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class TokenResponse {

  private String accessToken;
  private String refreshToken;
  private String tokenType;
  private long expiresInSeconds;
  private Long userId;
  private Long employeeId;
  private String displayName;
  private List<String> roles;
  private boolean mustChangePassword;
}
