package vn.cty.chamcong.app.response;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Thông tin người dùng đang đăng nhập cùng danh sách quyền. */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class CurrentUserResponse {

  private Long userId;
  private String username;
  private String displayName;
  private Long employeeId;
  private Long departmentId;
  private Long branchId;
  private String dataScope;
  private List<String> roles;
  private List<String> permissions;
}
