package vn.cty.chamcong.domain.calc;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import vn.cty.chamcong.domain.enums.AttendanceStatus;
import vn.cty.chamcong.domain.enums.DayType;
import vn.cty.chamcong.domain.enums.MinuteRounding;
import vn.cty.chamcong.domain.enums.MissingPunchPolicy;
import vn.cty.chamcong.domain.enums.PairStrategy;
import vn.cty.chamcong.domain.enums.PunchRole;
import vn.cty.chamcong.domain.exceptions.AttendanceLockedException;

/**
 * Bộ ca kiểm thử bắt buộc của engine tính công — CLAUDE.md mục 10.
 *
 * <p>Toàn bộ test chạy thuần trong bộ nhớ, không cần Spring context và không cần database.
 * Đây là chủ ý thiết kế: luật nghiệp vụ phải kiểm chứng được trong vài mili giây để
 * việc sửa luật không bao giờ bị ngại.
 */
@DisplayName("DailyCalculator — luật tính công theo ngày")
class DailyCalculatorTest {

    private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");
    /** Thứ hai, ngày làm việc bình thường. */
    private static final LocalDate D = LocalDate.of(2026, 8, 10);

    private final DailyCalculator engine = new DailyCalculator();

    // ------------------------------------------------------------------
    // Tiện ích dựng dữ liệu
    // ------------------------------------------------------------------

    private static Instant at(LocalDate date, int hour, int minute) {
        return ZonedDateTime.of(date, LocalTime.of(hour, minute), VN).toInstant();
    }

    private static Instant at(LocalDate date, int hour, int minute, int second) {
        return ZonedDateTime.of(date, LocalTime.of(hour, minute, second), VN).toInstant();
    }

    private static ShiftSpec office() {
        return ShiftSpec.officeDefault();
    }

    /** Ca đêm 22:00–06:00, không nghỉ giữa ca. */
    private static ShiftSpec nightShift() {
        return new ShiftSpec(3L, "CA3",
                LocalTime.of(22, 0), LocalTime.of(6, 0), true,
                0, 480,
                0, 0,
                180, 240, 240, 300,
                180, 420,
                false, true, 30, true,
                List.of());
    }

    private static DailyCalcInput.Builder input() {
        return DailyCalcInput.builder(1L, D).zone(VN);
    }

    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Ngày làm việc bình thường")
    class NormalDay {

        @Test
        @DisplayName("01 — vào 07:55 ra 17:05 thì đủ 480 phút công")
        void fullDay() {
            DailyCalcResult r = engine.calculate(input()
                    .roster(RosterDay.working(office()))
                    .punch(PunchRecord.of(1, at(D, 7, 55)))
                    .punch(PunchRecord.of(2, at(D, 17, 5)))
                    .build());

            assertThat(r.getWorkMinutes()).isEqualTo(480);
            assertThat(r.getStatus()).isEqualTo(AttendanceStatus.NORMAL);
            assertThat(r.getLateMinutes()).isZero();
            assertThat(r.getWorkDayValue()).isEqualByComparingTo("1.00");
            assertThat(r.isHasViolation()).isFalse();
        }

        @Test
        @DisplayName("02 — vào 08:03 trong dung sai 5 phút: không vi phạm nhưng vẫn mất 3 phút công")
        void withinGrace() {
            DailyCalcResult r = engine.calculate(input()
                    .roster(RosterDay.working(office()))
                    .punch(PunchRecord.of(1, at(D, 8, 3)))
                    .punch(PunchRecord.of(2, at(D, 17, 0)))
                    .build());

            assertThat(r.getLateMinutes()).isZero();
            assertThat(r.getStatus()).isEqualTo(AttendanceStatus.NORMAL);
            assertThat(r.getWorkMinutes()).isEqualTo(477);
        }

        @Test
        @DisplayName("03 — vào 08:12 vượt dung sai: đi muộn 7 phút")
        void late() {
            DailyCalcResult r = engine.calculate(input()
                    .roster(RosterDay.working(office()))
                    .punch(PunchRecord.of(1, at(D, 8, 12)))
                    .punch(PunchRecord.of(2, at(D, 17, 0)))
                    .build());

            assertThat(r.getLateMinutes()).isEqualTo(7);
            assertThat(r.getStatus()).isEqualTo(AttendanceStatus.LATE);
            assertThat(r.isHasViolation()).isTrue();
        }

        @Test
        @DisplayName("13 — bốn punch với chiến lược FIRST_LAST: lấy sớm nhất và muộn nhất")
        void fourPunchesFirstLast() {
            DailyCalcResult r = engine.calculate(input()
                    .roster(RosterDay.working(office()))
                    .punch(PunchRecord.of(1, at(D, 8, 0)))
                    .punch(PunchRecord.of(2, at(D, 12, 0)))
                    .punch(PunchRecord.of(3, at(D, 13, 0)))
                    .punch(PunchRecord.of(4, at(D, 17, 0)))
                    .build());

            assertThat(r.getWorkMinutes()).isEqualTo(480);
            assertThat(r.getPunchCount()).isEqualTo(4);
            assertThat(r.getPunchUsages())
                    .filteredOn(u -> u.role() == PunchRole.IGNORED)
                    .hasSize(2);
        }

        @Test
        @DisplayName("14 — hai punch cách nhau 30 giây thì punch sau bị lọc trùng")
        void deduplicatesRapidPunches() {
            DailyCalcResult r = engine.calculate(input()
                    .roster(RosterDay.working(office()))
                    .punch(PunchRecord.of(1, at(D, 8, 0, 0)))
                    .punch(PunchRecord.of(2, at(D, 8, 0, 30)))
                    .punch(PunchRecord.of(3, at(D, 17, 0)))
                    .build());

            assertThat(r.getPunchCount()).isEqualTo(2);
            assertThat(r.getWorkMinutes()).isEqualTo(480);
            assertThat(r.getStatus()).isEqualTo(AttendanceStatus.NORMAL);
        }
    }

    @Nested
    @DisplayName("Thiếu dữ liệu chấm công")
    class MissingData {

        @Test
        @DisplayName("04 — chỉ có punch vào: đánh dấu thiếu chấm công, không tự suy giờ ra")
        void missingCheckOut() {
            DailyCalcResult r = engine.calculate(input()
                    .roster(RosterDay.working(office()))
                    .punch(PunchRecord.of(1, at(D, 8, 0)))
                    .build());

            assertThat(r.getStatus()).isEqualTo(AttendanceStatus.MISSING_PUNCH);
            assertThat(r.getWorkMinutes()).isZero();
            assertThat(r.getLastCheckOut()).isNull();
        }

        @Test
        @DisplayName("04b — cấu hình chính sách ABSENT thì tính vắng ngay")
        void missingPunchAsAbsent() {
            CalcConfig cfg = new CalcConfig(60, PairStrategy.FIRST_LAST,
                    LocalTime.of(22, 0), LocalTime.of(6, 0),
                    1, MinuteRounding.FLOOR, MissingPunchPolicy.ABSENT);

            DailyCalcResult r = engine.calculate(input()
                    .roster(RosterDay.working(office()))
                    .punch(PunchRecord.of(1, at(D, 8, 0)))
                    .config(cfg)
                    .build());

            assertThat(r.getStatus()).isEqualTo(AttendanceStatus.ABSENT);
        }

        @Test
        @DisplayName("05 — không punch nào trong ngày làm việc: vắng cả ngày")
        void absent() {
            DailyCalcResult r = engine.calculate(input()
                    .roster(RosterDay.working(office()))
                    .build());

            assertThat(r.getStatus()).isEqualTo(AttendanceStatus.ABSENT);
            assertThat(r.getAbsentMinutes()).isEqualTo(480);
        }

        @Test
        @DisplayName("16 — đơn giải trình được duyệt bù giờ ra, trạng thái trở lại bình thường")
        void adjustmentFillsMissingPunch() {
            DailyCalcResult r = engine.calculate(input()
                    .roster(RosterDay.working(office()))
                    .punch(PunchRecord.of(1, at(D, 8, 0)))
                    .adjustment(new AdjustmentOverride(55L, null, at(D, 17, 0)))
                    .build());

            assertThat(r.getStatus()).isEqualTo(AttendanceStatus.NORMAL);
            assertThat(r.getWorkMinutes()).isEqualTo(480);
            assertThat(r.getAppliedAdjustmentId()).isEqualTo(55L);
        }
    }

    @Nested
    @DisplayName("Nghỉ phép")
    class Leave {

        @Test
        @DisplayName("06 — nghỉ cả ngày đã duyệt: không tính vắng")
        void fullDayLeave() {
            DailyCalcResult r = engine.calculate(input()
                    .roster(RosterDay.working(office()))
                    .leave(LeaveSpan.fullDay(77L, 1L, 480))
                    .build());

            assertThat(r.getStatus()).isEqualTo(AttendanceStatus.ON_LEAVE);
            assertThat(r.getLeaveDayValue()).isEqualByComparingTo("1.00");
            assertThat(r.getAppliedLeaveId()).isEqualTo(77L);
            assertThat(r.getAbsentMinutes()).isZero();
        }

        @Test
        @DisplayName("15 — nghỉ sáng làm chiều: 0,5 công làm + 0,5 công phép, KHÔNG tính đi muộn")
        void halfDayLeaveThenWork() {
            DailyCalcResult r = engine.calculate(input()
                    .roster(RosterDay.working(office()))
                    .leave(LeaveSpan.morning(88L, 1L, 480))
                    .punch(PunchRecord.of(1, at(D, 13, 0)))
                    .punch(PunchRecord.of(2, at(D, 17, 0)))
                    .build());

            assertThat(r.getWorkDayValue()).isEqualByComparingTo("0.50");
            assertThat(r.getLeaveDayValue()).isEqualByComparingTo("0.50");
            assertThat(r.paidDayValue()).isEqualByComparingTo("1.00");
            assertThat(r.getLateMinutes())
                    .as("nghỉ phép buổi sáng thì vào lúc 13:00 là đúng giờ")
                    .isZero();
            assertThat(r.getStatus()).isEqualTo(AttendanceStatus.NORMAL);
        }
    }

    @Nested
    @DisplayName("Ca đêm")
    class NightShift {

        @Test
        @DisplayName("07 — ca 22:00–06:00: cả hai punch thuộc cùng một ngày công, 480 phút đêm")
        void nightShiftAcrossMidnight() {
            DailyCalcResult r = engine.calculate(input()
                    .roster(RosterDay.working(nightShift()))
                    .punch(PunchRecord.of(1, at(D, 21, 50)))
                    .punch(PunchRecord.of(2, at(D.plusDays(1), 6, 5)))
                    .build());

            assertThat(r.getWorkMinutes()).isEqualTo(480);
            assertThat(r.getNightMinutes()).isEqualTo(480);
            assertThat(r.getStatus()).isEqualTo(AttendanceStatus.NORMAL);
        }

        @Test
        @DisplayName("08 — tăng ca 06:00–08:00 sau ca đêm không phải giờ đêm")
        void overtimeAfterNightShiftIsNotNight() {
            DailyCalcResult r = engine.calculate(input()
                    .roster(RosterDay.working(nightShift()))
                    .punch(PunchRecord.of(1, at(D, 22, 0)))
                    .punch(PunchRecord.of(2, at(D.plusDays(1), 8, 0)))
                    .overtime(OvertimeApproval.of(9L, 120))
                    .build());

            assertThat(r.getOtWeekdayMinutes()).isEqualTo(120);
            assertThat(r.getOtNightMinutes()).isZero();
            assertThat(r.getNightMinutes()).isEqualTo(480);
        }
    }

    @Nested
    @DisplayName("Tăng ca")
    class Overtime {

        @Test
        @DisplayName("09 — làm ngày nghỉ hằng tuần: toàn bộ giờ vào quỹ OT 200%")
        void weeklyRestWork() {
            DailyCalcResult r = engine.calculate(input()
                    .roster(RosterDay.weeklyRest())
                    .punch(PunchRecord.of(1, at(D, 8, 0)))
                    .punch(PunchRecord.of(2, at(D, 16, 0)))
                    .overtime(OvertimeApproval.of(10L, 480))
                    .build());

            assertThat(r.getOtWeeklyRestMinutes()).isEqualTo(480);
            assertThat(r.getOtWeekdayMinutes()).isZero();
            assertThat(r.getDayType()).isEqualTo(DayType.WEEKLY_REST);
        }

        @Test
        @DisplayName("10 — làm ngày lễ: toàn bộ giờ vào quỹ OT 300%")
        void holidayWork() {
            DailyCalcResult r = engine.calculate(input()
                    .roster(RosterDay.holiday())
                    .punch(PunchRecord.of(1, at(D, 8, 0)))
                    .punch(PunchRecord.of(2, at(D, 16, 0)))
                    .overtime(OvertimeApproval.of(11L, 480))
                    .build());

            assertThat(r.getOtHolidayMinutes()).isEqualTo(480);
            assertThat(r.getDayType()).isEqualTo(DayType.HOLIDAY);
        }

        @Test
        @DisplayName("11 — ở lại muộn nhưng không có đơn tăng ca: không tính OT, có ghi chú")
        void noOvertimeWithoutRequest() {
            DailyCalcResult r = engine.calculate(input()
                    .roster(RosterDay.working(office()))
                    .punch(PunchRecord.of(1, at(D, 8, 0)))
                    .punch(PunchRecord.of(2, at(D, 20, 0)))
                    .build());

            assertThat(r.getOtTotalMinutes()).isZero();
            assertThat(r.getWorkMinutes()).isEqualTo(480);
            assertThat(r.getNotes()).isNotEmpty();
        }

        @Test
        @DisplayName("12 — thực tế 180 phút nhưng chỉ duyệt 120 phút: lấy số nhỏ hơn")
        void overtimeCappedByApproval() {
            DailyCalcResult r = engine.calculate(input()
                    .roster(RosterDay.working(office()))
                    .punch(PunchRecord.of(1, at(D, 8, 0)))
                    .punch(PunchRecord.of(2, at(D, 20, 0)))
                    .overtime(OvertimeApproval.of(12L, 120))
                    .build());

            assertThat(r.getOtWeekdayMinutes()).isEqualTo(120);
            assertThat(r.getAppliedOvertimeId()).isEqualTo(12L);
        }

        @Test
        @DisplayName("làm tròn OT xuống bội số 15 phút khi được cấu hình")
        void overtimeRounding() {
            CalcConfig cfg = new CalcConfig(60, PairStrategy.FIRST_LAST,
                    LocalTime.of(22, 0), LocalTime.of(6, 0),
                    15, MinuteRounding.FLOOR, MissingPunchPolicy.FLAG);

            DailyCalcResult r = engine.calculate(input()
                    .roster(RosterDay.working(office()))
                    .punch(PunchRecord.of(1, at(D, 8, 0)))
                    .punch(PunchRecord.of(2, at(D, 17, 47)))
                    .overtime(OvertimeApproval.of(14L, 120))
                    .config(cfg)
                    .build());

            assertThat(r.getOtWeekdayMinutes())
                    .as("47 phút làm tròn xuống bội số 15 còn 45")
                    .isEqualTo(45);
        }
    }

    @Nested
    @DisplayName("Bất biến của engine")
    class Invariants {

        @Test
        @DisplayName("18 — không được tính lại ngày đã khoá kỳ")
        void lockedDayIsImmutable() {
            DailyCalcInput in = input()
                    .roster(RosterDay.working(office()))
                    .punch(PunchRecord.of(1, at(D, 8, 0)))
                    .locked(true)
                    .build();

            assertThatThrownBy(() -> engine.calculate(in))
                    .isInstanceOf(AttendanceLockedException.class)
                    .hasMessageContaining("đã bị khoá");
        }

        @Test
        @DisplayName("19 — gọi nhiều lần với cùng input cho ra kết quả giống hệt")
        void idempotent() {
            DailyCalcInput in = input()
                    .roster(RosterDay.working(office()))
                    .punch(PunchRecord.of(1, at(D, 8, 12)))
                    .punch(PunchRecord.of(2, at(D, 19, 30)))
                    .overtime(OvertimeApproval.of(13L, 90))
                    .build();

            String first = engine.calculate(in).toString();
            String second = engine.calculate(in).toString();
            String third = engine.calculate(in).toString();

            assertThat(first).isEqualTo(second).isEqualTo(third);
        }

        @Test
        @DisplayName("số phút không bao giờ âm dù dữ liệu punch bất thường")
        void neverNegative() {
            DailyCalcResult r = engine.calculate(input()
                    .roster(RosterDay.working(office()))
                    .punch(PunchRecord.of(1, at(D, 11, 0)))
                    .punch(PunchRecord.of(2, at(D, 11, 30)))
                    .build());

            assertThat(r.getWorkMinutes()).isGreaterThanOrEqualTo(0);
            assertThat(r.getLateMinutes()).isGreaterThanOrEqualTo(0);
            assertThat(r.getEarlyLeaveMinutes()).isGreaterThanOrEqualTo(0);
            assertThat(r.getOtTotalMinutes()).isGreaterThanOrEqualTo(0);
            assertThat(r.getWorkDayValue()).isGreaterThanOrEqualTo(BigDecimal.ZERO);
        }
    }
}
