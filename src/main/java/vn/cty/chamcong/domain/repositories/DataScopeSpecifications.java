package vn.cty.chamcong.domain.repositories;

import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;

import vn.cty.chamcong.config.security.AppUserPrincipal;
import vn.cty.chamcong.domain.entities.Department;
import vn.cty.chamcong.domain.entities.Employee;

/**
 * Điều kiện lọc dữ liệu theo phạm vi của người dùng đang đăng nhập.
 *
 * <p>Mọi truy vấn danh sách nhân viên phải nối thêm {@link #forPrincipal} — nếu không, người có
 * vai trò phạm vi hẹp vẫn đọc được toàn bộ công ty. Đây là chốt chặn ở tầng truy vấn, bổ sung
 * cho kiểm tra quyền chức năng bằng {@code @PreAuthorize}.
 */
public final class DataScopeSpecifications {

    private DataScopeSpecifications() {
    }

    public static Specification<Employee> forPrincipal(AppUserPrincipal principal) {
        return switch (principal.getDataScope()) {
            case ALL -> (root, query, cb) -> cb.conjunction();

            case BRANCH -> (root, query, cb) -> principal.getBranchId() == null
                    ? cb.disjunction()
                    : cb.equal(root.get("branchId"), principal.getBranchId());

            case DEPARTMENT -> (root, query, cb) -> principal.getDepartmentId() == null
                    ? cb.disjunction()
                    : cb.equal(root.get("departmentId"), principal.getDepartmentId());

            case DEPARTMENT_TREE -> departmentTree(principal);

            case SELF -> (root, query, cb) -> principal.getEmployeeId() == null
                    ? cb.disjunction()
                    : cb.equal(root.get("id"), principal.getEmployeeId());
        };
    }

    /**
     * Phòng ban của người dùng và toàn bộ phòng ban cấp dưới.
     *
     * <p>Dùng subquery trên {@code tree_path} thay vì đệ quy: materialized path cho phép
     * lấy cả nhánh chỉ bằng một điều kiện LIKE.
     */
    private static Specification<Employee> departmentTree(AppUserPrincipal principal) {
        return (root, query, cb) -> {
            Long departmentId = principal.getDepartmentId();
            String path = principal.getDepartmentPath();
            if (departmentId == null) {
                return cb.disjunction();
            }
            if (path == null || path.isBlank()) {
                return cb.equal(root.get("departmentId"), departmentId);
            }

            Subquery<Long> subtree = query.subquery(Long.class);
            var department = subtree.from(Department.class);
            subtree.select(department.get("id"))
                    .where(cb.like(department.get("treePath"), path + "%"));

            return cb.or(
                    cb.equal(root.get("departmentId"), departmentId),
                    root.get("departmentId").in(subtree));
        };
    }

    /** Tìm theo mã nhân viên, họ tên hoặc số điện thoại. */
    public static Specification<Employee> keyword(String keyword) {
        String pattern = "%" + keyword.trim().toLowerCase() + "%";
        return (root, query, cb) -> cb.or(
                cb.like(cb.lower(root.get("employeeCode")), pattern),
                cb.like(cb.lower(root.get("fullName")), pattern),
                cb.like(cb.lower(cb.coalesce(root.get("phone"), "")), pattern));
    }
}
