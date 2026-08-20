package vn.cty.chamcong.domain.calc;

import java.time.LocalTime;

/**
 * Một khoảng nghỉ trong ca — bản chiếu của {@code att.shift_break}.
 *
 * @param startTime giờ bắt đầu nghỉ
 * @param endTime   giờ kết thúc nghỉ
 * @param paid      true = nghỉ vẫn tính lương (không trừ khỏi công)
 */
public record BreakSpec(LocalTime startTime, LocalTime endTime, boolean paid) {
}
