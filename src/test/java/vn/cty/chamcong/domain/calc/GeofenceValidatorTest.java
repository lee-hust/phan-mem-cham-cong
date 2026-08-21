package vn.cty.chamcong.domain.calc;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import vn.cty.chamcong.domain.enums.AttendanceStatus;

/**
 * Ca 17 của bộ kiểm thử bắt buộc — CLAUDE.md mục 10:
 * punch GPS cách chi nhánh 500m trong khi geofence là 200m thì bị đánh dấu không hợp lệ
 * và KHÔNG được đi vào phép tính công.
 *
 * <p>Ca này không cần database. {@link GeofenceValidator} là hàm thuần, còn
 * {@link PunchRecord} theo thiết kế đã là "bản chiếu của att.raw_punch đã lọc is_valid = true"
 * — nghĩa là punch ngoài hàng rào phải bị loại <b>trước khi</b> dựng {@link DailyCalcInput}.
 * Test cuối cùng ở đây kiểm chứng đúng phép hợp thành đó.
 */
@DisplayName("GeofenceValidator — chấm công theo vị trí")
class GeofenceValidatorTest {

    private final GeofenceValidator validator = new GeofenceValidator();

    /** Trụ sở Hà Nội trong V4__seed_master_data.sql, bán kính cho phép 200m. */
    private static final GeoPoint BRANCH_HN = new GeoPoint(21.0278, 105.8342);
    private static final int FENCE_RADIUS_M = 200;

    /** Cùng kinh độ, lệch vĩ độ 0,0045° ≈ 500m về phía bắc. */
    private static final GeoPoint FAR_500M = new GeoPoint(21.0323, 105.8342);
    /** Lệch 0,0013490° ≈ 150m — vẫn trong hàng rào. */
    private static final GeoPoint NEAR_150M = new GeoPoint(21.0291490, 105.8342);
    /** ≈199m — sát mép trong. */
    private static final GeoPoint EDGE_INSIDE_199M = new GeoPoint(21.0295896, 105.8342);
    /** ≈201m — sát mép ngoài. */
    private static final GeoPoint EDGE_OUTSIDE_201M = new GeoPoint(21.0296076, 105.8342);

    @Nested
    @DisplayName("Đo khoảng cách")
    class Distance {

        @Test
        @DisplayName("một độ vĩ tuyến ≈ 111,195 km")
        void oneDegreeOfLatitude() {
            double d = validator.distanceMeters(new GeoPoint(0, 0), new GeoPoint(1, 0));
            assertThat(d).isCloseTo(111_195.0, within(2.0));
        }

        @Test
        @DisplayName("hai điểm trùng nhau thì khoảng cách bằng 0")
        void samePointIsZero() {
            assertThat(validator.distanceMeters(BRANCH_HN, BRANCH_HN)).isZero();
        }

        @Test
        @DisplayName("khoảng cách đối xứng: A→B bằng B→A")
        void symmetric() {
            assertThat(validator.distanceMeters(BRANCH_HN, FAR_500M))
                    .isEqualTo(validator.distanceMeters(FAR_500M, BRANCH_HN));
        }

        @Test
        @DisplayName("điểm mô phỏng 500m đo ra đúng ≈500m")
        void fivehundredMetersIsFivehundredMeters() {
            assertThat(validator.distanceMeters(BRANCH_HN, FAR_500M))
                    .as("neu con so nay lech nhieu thi cong thuc Haversine da sai")
                    .isCloseTo(500.0, within(1.0));
        }
    }

    @Nested
    @DisplayName("Hàng rào địa lý")
    class Fence {

        @Test
        @DisplayName("17 — punch cách chi nhánh 500m với hàng rào 200m thì KHÔNG hợp lệ")
        void outsideFenceIsRejected() {
            assertThat(validator.withinFence(FAR_500M, BRANCH_HN, FENCE_RADIUS_M)).isFalse();
        }

        @Test
        @DisplayName("punch cách 150m thì hợp lệ")
        void insideFenceIsAccepted() {
            assertThat(validator.withinFence(NEAR_150M, BRANCH_HN, FENCE_RADIUS_M)).isTrue();
        }

        @Test
        @DisplayName("mép trong 199m nhận, mép ngoài 201m loại")
        void edgeCases() {
            assertThat(validator.withinFence(EDGE_INSIDE_199M, BRANCH_HN, FENCE_RADIUS_M)).isTrue();
            assertThat(validator.withinFence(EDGE_OUTSIDE_201M, BRANCH_HN, FENCE_RADIUS_M)).isFalse();
        }

        @Test
        @DisplayName("đứng đúng tại chi nhánh thì hợp lệ ngay cả khi bán kính bằng 0")
        void boundaryIsInclusive() {
            assertThat(validator.withinFence(BRANCH_HN, BRANCH_HN, 0))
                    .as("dieu kien la <=, khong phai <")
                    .isTrue();
        }
    }

    @Nested
    @DisplayName("Punch bị loại không đi vào phép tính công")
    class ExcludedFromCalculation {

        private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");
        /** Thứ hai, ngày làm việc bình thường. */
        private static final LocalDate D = LocalDate.of(2026, 8, 10);

        private final DailyCalculator engine = new DailyCalculator();

        private static Instant at(int hour, int minute) {
            return ZonedDateTime.of(D, LocalTime.of(hour, minute), VN).toInstant();
        }

        /** Đúng thứ tự mà tầng thu thập dữ liệu phải làm: lọc theo hàng rào rồi mới dựng input. */
        private List<PunchRecord> keepInsideFence(List<PunchRecord> punches, List<GeoPoint> where) {
            List<PunchRecord> kept = new ArrayList<>();
            for (int i = 0; i < punches.size(); i++) {
                if (validator.withinFence(where.get(i), BRANCH_HN, FENCE_RADIUS_M)) {
                    kept.add(punches.get(i));
                }
            }
            return kept;
        }

        @Test
        @DisplayName("17b — cả hai punch đều ngoài hàng rào thì ngày đó vắng, không có công")
        void allPunchesOutsideFenceMeansAbsent() {
            List<PunchRecord> raw = List.of(
                    PunchRecord.of(1, at(8, 0)),
                    PunchRecord.of(2, at(17, 0)));
            List<PunchRecord> valid = keepInsideFence(raw, List.of(FAR_500M, FAR_500M));

            assertThat(valid).as("ca hai punch phai bi loai truoc khi vao engine").isEmpty();

            DailyCalcResult r = engine.calculate(DailyCalcInput.builder(1L, D)
                    .zone(VN)
                    .roster(RosterDay.working(ShiftSpec.officeDefault()))
                    .punches(valid)
                    .build());

            assertThat(r.getStatus()).isEqualTo(AttendanceStatus.ABSENT);
            assertThat(r.getWorkMinutes()).isZero();
            assertThat(r.getAbsentMinutes()).isEqualTo(480);
        }

        @Test
        @DisplayName("17c — chỉ punch ra ngoài hàng rào thì còn lại một punch, thành thiếu chấm công")
        void onePunchOutsideFenceMeansMissingPunch() {
            List<PunchRecord> raw = List.of(
                    PunchRecord.of(1, at(8, 0)),
                    PunchRecord.of(2, at(17, 0)));
            List<PunchRecord> valid = keepInsideFence(raw, List.of(NEAR_150M, FAR_500M));

            assertThat(valid).hasSize(1);

            DailyCalcResult r = engine.calculate(DailyCalcInput.builder(1L, D)
                    .zone(VN)
                    .roster(RosterDay.working(ShiftSpec.officeDefault()))
                    .punches(valid)
                    .build());

            assertThat(r.getStatus()).isEqualTo(AttendanceStatus.MISSING_PUNCH);
            assertThat(r.getWorkMinutes()).isZero();
        }
    }
}
