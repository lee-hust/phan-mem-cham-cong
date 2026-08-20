package vn.cty.chamcong.app.dtos;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Yêu cầu làm mới access token hoặc thu hồi phiên. */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class RefreshTokenDto {

  @NotBlank(message = "Refresh token không được để trống")
  private String refreshToken;
}
