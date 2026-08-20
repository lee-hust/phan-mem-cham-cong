package vn.cty.chamcong.domain.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import vn.cty.chamcong.domain.calc.BreakSpec;
import vn.cty.chamcong.domain.calc.ShiftSpec;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/** Ca làm việc. Chuyển sang {@link ShiftSpec} khi đưa vào engine tính công. */
@Entity
@Table(name = "shift", schema = "att")
@Getter
@Setter
@NoArgsConstructor
public class Shift {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 30)
    private String code;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(name = "start_time", nullable = false)
    private LocalTime startTime;

    @Column(name = "end_time", nullable = false)
    private LocalTime endTime;

    @Column(name = "cross_midnight", nullable = false)
    private boolean crossMidnight;

    @Column(name = "break_minutes", nullable = false)
    private int breakMinutes = 60;

    @Column(name = "standard_work_minutes", nullable = false)
    private int standardWorkMinutes = 480;

    @Column(name = "late_grace_minutes", nullable = false)
    private int lateGraceMinutes;

    @Column(name = "early_leave_grace_minutes", nullable = false)
    private int earlyLeaveGraceMinutes;

    @Column(name = "check_in_window_before", nullable = false)
    private int checkInWindowBefore = 180;

    @Column(name = "check_in_window_after", nullable = false)
    private int checkInWindowAfter = 240;

    @Column(name = "check_out_window_before", nullable = false)
    private int checkOutWindowBefore = 240;

    @Column(name = "check_out_window_after", nullable = false)
    private int checkOutWindowAfter = 300;

    @Column(name = "min_minutes_half_day", nullable = false)
    private int minMinutesHalfDay = 180;

    @Column(name = "min_minutes_full_day", nullable = false)
    private int minMinutesFullDay = 420;

    @Column(name = "is_flexible", nullable = false)
    private boolean flexible;

    @Column(name = "allow_ot_before", nullable = false)
    private boolean allowOtBefore;

    @Column(name = "allow_ot_after", nullable = false)
    private boolean allowOtAfter = true;

    @Column(name = "ot_min_minutes", nullable = false)
    private int otMinMinutes = 30;

    @Column(name = "ot_require_request", nullable = false)
    private boolean otRequireRequest = true;

    @Column(name = "is_night_shift", nullable = false)
    private boolean nightShift;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @OneToMany(fetch = FetchType.LAZY)
    @JoinColumn(name = "shift_id")
    @OrderBy("sortOrder ASC")
    private List<ShiftBreak> breaks = new ArrayList<>();

    /** Chuyển sang bản chiếu thuần Java dùng cho engine tính công. */
    public ShiftSpec toSpec() {
        List<BreakSpec> breakSpecs = new ArrayList<>();
        for (ShiftBreak b : breaks) {
            breakSpecs.add(new BreakSpec(b.getStartTime(), b.getEndTime(), b.isPaid()));
        }
        return new ShiftSpec(id, code, startTime, endTime, crossMidnight,
                breakMinutes, standardWorkMinutes,
                lateGraceMinutes, earlyLeaveGraceMinutes,
                checkInWindowBefore, checkInWindowAfter,
                checkOutWindowBefore, checkOutWindowAfter,
                minMinutesHalfDay, minMinutesFullDay,
                allowOtBefore, allowOtAfter, otMinMinutes, otRequireRequest,
                breakSpecs);
    }
}
