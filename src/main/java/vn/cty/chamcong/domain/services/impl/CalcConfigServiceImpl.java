package vn.cty.chamcong.domain.services.impl;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.cty.chamcong.domain.calc.CalcConfig;
import vn.cty.chamcong.domain.entities.SysConfig;
import vn.cty.chamcong.domain.enums.MinuteRounding;
import vn.cty.chamcong.domain.enums.MissingPunchPolicy;
import vn.cty.chamcong.domain.enums.PairStrategy;
import vn.cty.chamcong.domain.repositories.SysConfigRepository;
import vn.cty.chamcong.domain.services.CalcConfigService;

/**
 * Nạp tham số engine tính công từ bảng {@code sys.config}.
 *
 * <p>Giá trị được cache 5 phút trong bộ nhớ vì job tính công gọi hàm này hàng chục nghìn lần
 * mỗi lần chạy. Sửa cấu hình trong màn hình quản trị nên gọi {@link #invalidate()} để có
 * hiệu lực ngay thay vì chờ hết hạn cache.
 *
 * <p>Giá trị sai kiểu hoặc thiếu không làm hỏng việc tính công: ghi cảnh báo rồi dùng mặc định.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CalcConfigServiceImpl implements CalcConfigService {

  private static final Duration TTL = Duration.ofMinutes(5);

  private final SysConfigRepository configRepository;
  private final AtomicReference<Cached> cache = new AtomicReference<>();

  private record Cached(CalcConfig config, Instant loadedAt) {

    boolean isFresh() {
      return Instant.now().isBefore(loadedAt.plus(TTL));
    }
  }

  @Override
  @Transactional(readOnly = true)
  public CalcConfig get() {
    Cached current = cache.get();
    if (current != null && current.isFresh()) {
      return current.config();
    }
    CalcConfig loaded = load();
    cache.set(new Cached(loaded, Instant.now()));
    return loaded;
  }

  @Override
  public void invalidate() {
    cache.set(null);
  }

  private CalcConfig load() {
    Map<String, String> values =
        configRepository.findByGroupName("ATTENDANCE").stream()
            .collect(
                Collectors.toMap(
                    SysConfig::getConfigKey, SysConfig::getConfigValue, (a, b) -> a));

    CalcConfig defaults = CalcConfig.defaults();
    return new CalcConfig(
        readInt(values, "attendance.duplicate_window_seconds", defaults.duplicateWindowSeconds()),
        readEnum(values, "attendance.pair_strategy", PairStrategy.class, defaults.pairStrategy()),
        readTime(values, "attendance.night_start", defaults.nightStart()),
        readTime(values, "attendance.night_end", defaults.nightEnd()),
        readInt(values, "attendance.rounding_minutes", defaults.roundingMinutes()),
        readEnum(values, "attendance.rounding_mode", MinuteRounding.class, defaults.roundingMode()),
        readEnum(
            values,
            "attendance.missing_punch_policy",
            MissingPunchPolicy.class,
            defaults.missingPunchPolicy()));
  }

  private int readInt(Map<String, String> values, String key, int fallback) {
    return read(values, key, fallback, Integer::parseInt);
  }

  private LocalTime readTime(Map<String, String> values, String key, LocalTime fallback) {
    return read(values, key, fallback, LocalTime::parse);
  }

  private <E extends Enum<E>> E readEnum(
      Map<String, String> values, String key, Class<E> type, E fallback) {
    return read(values, key, fallback, raw -> Enum.valueOf(type, raw.trim().toUpperCase()));
  }

  private <T> T read(
      Map<String, String> values, String key, T fallback, Function<String, T> parser) {
    String raw = values.get(key);
    if (raw == null || raw.isBlank()) {
      return fallback;
    }
    try {
      return parser.apply(raw.trim());
    } catch (RuntimeException e) {
      log.warn("Giá trị cấu hình {} = '{}' không hợp lệ, dùng mặc định {}", key, raw, fallback);
      return fallback;
    }
  }
}
