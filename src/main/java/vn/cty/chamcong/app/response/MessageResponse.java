package vn.cty.chamcong.app.response;

import lombok.Builder;
import lombok.Data;

/** Phản hồi chỉ mang một thông điệp, dùng cho các thao tác xoá. */
@Data
@Builder
public class MessageResponse {

  private String message;
}
