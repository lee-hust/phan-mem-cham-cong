package vn.cty.chamcong.domain.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Một ngày cụ thể trong đơn nghỉ.
 *
 * <p>Đơn được bung ra từng ngày ngay khi tạo, đã loại ngày lễ và ngày nghỉ hằng tuần.
 * Nhờ vậy engine tính công tra cứu trực tiếp theo {@code (employeeId, leaveDate)} thay vì
 * phải quét khoảng ngày của mọi đơn.
 */
@Entity
@Table(name = "leave_request_day", schema = "att")
@Getter
@Setter
@NoArgsConstructor
public class LeaveRequestDay {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "request_id", nullable = false)
    private Long requestId;

    @Column(name = "leave_date", nullable = false)
    private LocalDate leaveDate;

    @Column(nullable = false, length = 10)
    private String session = "FULL";

    @Column(name = "day_fraction", nullable = false, precision = 4, scale = 2)
    private BigDecimal dayFraction = BigDecimal.ONE;

    @Column(name = "leave_minutes", nullable = false)
    private int leaveMinutes;

    @Column(name = "shift_id")
    private Long shiftId;
}
