package vn.cty.chamcong.domain.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Phòng ban, tổ chức dạng cây.
 *
 * <p>{@code treePath} là materialized path dạng {@code /1/5/12/} — nhờ nó truy vấn
 * "phòng ban và toàn bộ cấp dưới" chỉ cần một điều kiện LIKE, không phải đệ quy.
 */
@Entity
@Table(name = "department", schema = "org")
@Getter
@Setter
@NoArgsConstructor
public class Department {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "company_id", nullable = false)
    private Long companyId;

    @Column(name = "branch_id")
    private Long branchId;

    @Column(nullable = false, length = 30)
    private String code;

    @Column(nullable = false, length = 255)
    private String name;

    @Column(name = "parent_id")
    private Long parentId;

    @Column(name = "tree_path", nullable = false, length = 500)
    private String treePath = "/";

    @Column(name = "tree_level", nullable = false)
    private short treeLevel = 1;

    @Column(name = "manager_employee_id")
    private Long managerEmployeeId;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    /** Đường dẫn cây của phòng ban con trực tiếp. */
    public String childPath() {
        return treePath + id + "/";
    }
}
