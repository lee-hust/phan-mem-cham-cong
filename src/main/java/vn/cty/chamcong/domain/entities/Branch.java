package vn.cty.chamcong.domain.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/** Chi nhánh / địa điểm làm việc. Mang cả cấu hình hàng rào GPS cho chấm công mobile. */
@Entity
@Table(name = "branch", schema = "org")
@Getter
@Setter
@NoArgsConstructor
public class Branch {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "company_id", nullable = false)
    private Long companyId;

    @Column(nullable = false, length = 20)
    private String code;

    @Column(nullable = false, length = 255)
    private String name;

    @Column(length = 500)
    private String address;

    /** Vùng lương tối thiểu 1..4 theo Nghị định 293/2025/NĐ-CP. */
    @Column(name = "min_wage_region", nullable = false)
    private short minWageRegion = 1;

    @Column(precision = 10, scale = 7)
    private BigDecimal latitude;

    @Column(precision = 10, scale = 7)
    private BigDecimal longitude;

    @Column(name = "geofence_radius_m", nullable = false)
    private int geofenceRadiusM = 200;

    @Column(name = "allowed_wifi_ssid", length = 255)
    private String allowedWifiSsid;

    @Column(name = "allowed_ip_cidr", length = 500)
    private String allowedIpCidr;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    public boolean hasCoordinates() {
        return latitude != null && longitude != null;
    }
}
