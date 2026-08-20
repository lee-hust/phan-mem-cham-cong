package vn.cty.chamcong.domain.calc;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Toàn bộ dữ liệu đầu vào để tính công một nhân viên trong một ngày.
 *
 * <p>Đây là ranh giới của tính idempotent (nguyên tắc số 2 trong CLAUDE.md): cùng một
 * {@code DailyCalcInput} luôn cho ra cùng một {@code DailyCalcResult}, không có trạng thái ẩn,
 * không đọc thêm gì từ database hay đồng hồ hệ thống.
 */
public final class DailyCalcInput {

    private final long employeeId;
    private final LocalDate workDate;
    private final ZoneId zone;
    private final RosterDay roster;
    private final List<PunchRecord> punches;
    private final List<LeaveSpan> leaves;
    private final List<OvertimeApproval> overtimes;
    private final AdjustmentOverride adjustment;
    private final boolean businessTrip;
    private final boolean locked;
    private final CalcConfig config;

    private DailyCalcInput(Builder b) {
        this.employeeId = b.employeeId;
        this.workDate = Objects.requireNonNull(b.workDate, "workDate không được null");
        this.zone = b.zone == null ? ZoneId.of("Asia/Ho_Chi_Minh") : b.zone;
        this.roster = b.roster == null ? RosterDay.dayOff() : b.roster;
        this.punches = List.copyOf(b.punches);
        this.leaves = List.copyOf(b.leaves);
        this.overtimes = List.copyOf(b.overtimes);
        this.adjustment = b.adjustment;
        this.businessTrip = b.businessTrip;
        this.locked = b.locked;
        this.config = b.config == null ? CalcConfig.defaults() : b.config;
    }

    public static Builder builder(long employeeId, LocalDate workDate) {
        return new Builder(employeeId, workDate);
    }

    public long employeeId() {
        return employeeId;
    }

    public LocalDate workDate() {
        return workDate;
    }

    public ZoneId zone() {
        return zone;
    }

    public RosterDay roster() {
        return roster;
    }

    public List<PunchRecord> punches() {
        return punches;
    }

    public List<LeaveSpan> leaves() {
        return leaves;
    }

    public List<OvertimeApproval> overtimes() {
        return overtimes;
    }

    public AdjustmentOverride adjustment() {
        return adjustment;
    }

    public boolean businessTrip() {
        return businessTrip;
    }

    public boolean locked() {
        return locked;
    }

    public CalcConfig config() {
        return config;
    }

    public static final class Builder {

        private final long employeeId;
        private final LocalDate workDate;
        private ZoneId zone;
        private RosterDay roster;
        private final List<PunchRecord> punches = new ArrayList<>();
        private final List<LeaveSpan> leaves = new ArrayList<>();
        private final List<OvertimeApproval> overtimes = new ArrayList<>();
        private AdjustmentOverride adjustment;
        private boolean businessTrip;
        private boolean locked;
        private CalcConfig config;

        private Builder(long employeeId, LocalDate workDate) {
            this.employeeId = employeeId;
            this.workDate = workDate;
        }

        public Builder zone(ZoneId value) {
            this.zone = value;
            return this;
        }

        public Builder roster(RosterDay value) {
            this.roster = value;
            return this;
        }

        public Builder punches(List<PunchRecord> value) {
            this.punches.clear();
            if (value != null) {
                this.punches.addAll(value);
            }
            return this;
        }

        public Builder punch(PunchRecord value) {
            this.punches.add(value);
            return this;
        }

        public Builder leaves(List<LeaveSpan> value) {
            this.leaves.clear();
            if (value != null) {
                this.leaves.addAll(value);
            }
            return this;
        }

        public Builder leave(LeaveSpan value) {
            this.leaves.add(value);
            return this;
        }

        public Builder overtimes(List<OvertimeApproval> value) {
            this.overtimes.clear();
            if (value != null) {
                this.overtimes.addAll(value);
            }
            return this;
        }

        public Builder overtime(OvertimeApproval value) {
            this.overtimes.add(value);
            return this;
        }

        public Builder adjustment(AdjustmentOverride value) {
            this.adjustment = value;
            return this;
        }

        public Builder businessTrip(boolean value) {
            this.businessTrip = value;
            return this;
        }

        public Builder locked(boolean value) {
            this.locked = value;
            return this;
        }

        public Builder config(CalcConfig value) {
            this.config = value;
            return this;
        }

        public DailyCalcInput build() {
            return new DailyCalcInput(this);
        }
    }
}
