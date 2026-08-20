package vn.cty.chamcong.app.response;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.OffsetDateTime;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Hai trường audit dùng chung cho mọi payload trả ra. */
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public abstract class BaseResponse {

  @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
  private OffsetDateTime createdAt;

  @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
  private OffsetDateTime updatedAt;
}
