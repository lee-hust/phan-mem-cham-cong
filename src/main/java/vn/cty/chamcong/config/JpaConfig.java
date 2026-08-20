package vn.cty.chamcong.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

import vn.cty.chamcong.config.security.SecurityUtils;

import java.util.Optional;

/** Bật auditing để tự điền created_by / updated_by từ người dùng đang đăng nhập. */
@Configuration
@EnableJpaAuditing(auditorAwareRef = "auditorAware")
public class JpaConfig {

    @Bean
    public AuditorAware<Long> auditorAware() {
        return () -> Optional.of(SecurityUtils.currentUserId().orElse(0L));
    }
}
