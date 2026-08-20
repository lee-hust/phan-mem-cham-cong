package vn.cty.chamcong.config;

import javax.sql.DataSource;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider;
import net.javacrumbs.shedlock.spring.annotation.EnableSchedulerLock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

/**
 * Hạ tầng cho các job theo lịch.
 *
 * <p>Hai vấn đề lớp này giải quyết:
 *
 * <ul>
 *   <li><b>Chạy trùng khi có nhiều instance.</b> ShedLock giữ khoá trong {@code sys.shedlock},
 *       instance nào giành được khoá mới chạy. Không có nó thì job tính lương chạy ba lần trên
 *       ba pod và sinh ba bộ phiếu lương.
 *   <li><b>Job dài chặn job khác.</b> Spring mặc định dùng đúng MỘT luồng cho toàn bộ
 *       {@code @Scheduled}; job tính công cả tháng chạy 20 phút sẽ chặn mọi job còn lại. Đặt
 *       pool 4 luồng để các job độc lập chạy song song.
 * </ul>
 *
 * <p>{@code usingDbTime()} bắt ShedLock lấy giờ từ PostgreSQL thay vì đồng hồ JVM — lệch giờ
 * giữa các máy chủ là nguyên nhân kinh điển khiến khoá phân tán hết hiệu lực sớm.
 */
@Configuration
@EnableSchedulerLock(defaultLockAtMostFor = "PT30M")
public class SchedulerConfig {

    private static final int POOL_SIZE = 4;

    @Bean
    public LockProvider lockProvider(DataSource dataSource) {
        return new JdbcTemplateLockProvider(
                JdbcTemplateLockProvider.Configuration.builder()
                        .withJdbcTemplate(new JdbcTemplate(dataSource))
                        .withTableName("sys.shedlock")
                        .usingDbTime()
                        .build());
    }

    @Bean
    public ThreadPoolTaskScheduler taskScheduler() {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(POOL_SIZE);
        scheduler.setThreadNamePrefix("chamcong-sched-");
        scheduler.setWaitForTasksToCompleteOnShutdown(true);
        scheduler.setAwaitTerminationSeconds(60);
        return scheduler;
    }
}
