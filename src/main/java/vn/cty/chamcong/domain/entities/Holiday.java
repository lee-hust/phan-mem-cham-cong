package vn.cty.chamcong.domain.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Ngày lễ, tết. Làm việc vào ngày này hưởng hệ số theo {@code otRate}. */
@Entity
@Table(name = "holiday", schema = "att")
@Getter
@Setter
@NoArgsConstructor
public class Holiday {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "company_id", nullable = false)
    private Long companyId;

    @Column(name = "holiday_date", nullable = false)
    private LocalDate holidayDate;

    @Column(nullable = false, length = 255)
    private String name;

    @Column(name = "holiday_type", nullable = false, length = 20)
    private String holidayType = "PUBLIC";

    @Column(name = "is_paid", nullable = false)
    private boolean paid = true;

    @Column(name = "ot_rate", nullable = false, precision = 5, scale = 2)
    private BigDecimal otRate = new BigDecimal("3.00");

    @Column(length = 255)
    private String note;
}
