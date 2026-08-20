package vn.cty.chamcong;

import java.util.TimeZone;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Điểm khởi động ứng dụng chấm công.
 *
 * <p>Đặt múi giờ JVM ngay từ đầu để mọi phép chuyển đổi giữa {@code Instant} và
 * {@code LocalDate} trong engine tính công đều nhất quán, kể cả khi container chạy ở UTC.
 *
 * <p>Không đặt {@code @EnableJpaAuditing} ở đây — đã có trong {@link
 * vn.cty.chamcong.config.JpaConfig} kèm {@code auditorAwareRef}.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
@EnableAsync
public class MainServiceApplication {

  public static void main(String[] args) {
    TimeZone.setDefault(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));
    SpringApplication.run(MainServiceApplication.class, args);
  }
}
