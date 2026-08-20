package vn.cty.chamcong.app.dtos;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Yêu cầu đăng nhập. */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class LoginDto {

  @NotBlank(message = "Tên đăng nhập không được để trống")
  @Size(max = 100, message = "Tên đăng nhập tối đa 100 ký tự")
  private String username;

  @NotBlank(message = "Mật khẩu không được để trống")
  private String password;

  private String deviceInfo;
}
