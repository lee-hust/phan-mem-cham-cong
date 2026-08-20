package vn.cty.chamcong.domain.calc;

import vn.cty.chamcong.domain.enums.DayType;

/**
 * Phân ca của một nhân viên trong một ngày — bản chiếu của {@code att.roster}
 * đã đối chiếu với {@code att.holiday}.
 *
 * @param dayType loại ngày sau khi đã xét ngày lễ và ngày nghỉ hằng tuần
 * @param shift   ca làm việc, null khi là ngày nghỉ không phân ca
 */
public record RosterDay(DayType dayType, ShiftSpec shift) {

    public static RosterDay working(ShiftSpec shift) {
        return new RosterDay(DayType.WORKING, shift);
    }

    public static RosterDay weeklyRest() {
        return new RosterDay(DayType.WEEKLY_REST, null);
    }

    public static RosterDay weeklyRest(ShiftSpec shift) {
        return new RosterDay(DayType.WEEKLY_REST, shift);
    }

    public static RosterDay holiday() {
        return new RosterDay(DayType.HOLIDAY, null);
    }

    public static RosterDay dayOff() {
        return new RosterDay(DayType.DAY_OFF, null);
    }

    public boolean hasShift() {
        return shift != null;
    }
}
