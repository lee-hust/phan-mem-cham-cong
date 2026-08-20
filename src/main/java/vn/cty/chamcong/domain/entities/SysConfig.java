package vn.cty.chamcong.domain.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.OffsetDateTime;

/**
 * Tham số cấu hình toàn hệ thống.
 *
 * <p>Nguyên tắc số 5 trong CLAUDE.md: mọi hằng số nghiệp vụ nằm ở đây, không hardcode trong code.
 */
@Entity
@Table(name = "config", schema = "sys")
@Getter
@Setter
@NoArgsConstructor
public class SysConfig {

    @Id
    @Column(name = "config_key", length = 100)
    private String configKey;

    @Column(name = "config_value", nullable = false, columnDefinition = "text")
    private String configValue;

    @Column(name = "value_type", nullable = false, length = 20)
    private String valueType = "STRING";

    @Column(name = "group_name", nullable = false, length = 50)
    private String groupName = "GENERAL";

    @Column(length = 500)
    private String description;

    @Column(name = "is_editable", nullable = false)
    private boolean editable = true;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt = OffsetDateTime.now();

    @Column(name = "updated_by")
    private Long updatedBy;
}
