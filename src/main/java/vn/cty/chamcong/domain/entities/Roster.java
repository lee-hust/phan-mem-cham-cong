package vn.cty.chamcong.domain.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * Phân ca đã vật chất hoá theo từng ngày.
 * Đây là nguồn sự thật duy nhất khi engine xác định ca của một ngày.
 */
@Entity
@Table(name = "roster", schema = "att",
        uniqueConstraints = @UniqueConstraint(columnNames = {"employee_id", "work_date"}))
@Getter
@Setter
@NoArgsConstructor
public class Roster {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "employee_id", nullable = false)
    private Long employeeId;

    @Column(name = "work_date", nullable = false)
    private LocalDate workDate;

    @Column(name = "shift_id")
    private Long shiftId;

    @Column(name = "is_day_off", nullable = false)
    private boolean dayOff;

    /** Ngày nghỉ hằng tuần theo Điều 111 BLLĐ — làm vào ngày này hưởng 200%. */
    @Column(name = "is_weekly_rest", nullable = false)
    private boolean weeklyRest;

    @Column(nullable = false, length = 20)
    private String source = "SCHEDULE";

    @Column(length = 255)
    private String note;

    @Column(name = "assigned_by")
    private Long assignedBy;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt = OffsetDateTime.now();

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt = OffsetDateTime.now();
}
