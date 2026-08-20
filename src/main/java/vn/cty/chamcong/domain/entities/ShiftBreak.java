package vn.cty.chamcong.domain.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalTime;

/** Khoảng nghỉ trong ca. Ca gãy được mô tả bằng một khoảng nghỉ dài ở giữa. */
@Entity
@Table(name = "shift_break", schema = "att")
@Getter
@Setter
@NoArgsConstructor
public class ShiftBreak {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "shift_id", nullable = false)
    private Long shiftId;

    @Column(name = "start_time", nullable = false)
    private LocalTime startTime;

    @Column(name = "end_time", nullable = false)
    private LocalTime endTime;

    @Column(name = "is_paid", nullable = false)
    private boolean paid;

    @Column(name = "require_punch", nullable = false)
    private boolean requirePunch;

    @Column(name = "sort_order", nullable = false)
    private short sortOrder = 1;
}
