package vn.cty.chamcong.domain.enums;

/**
 * Phạm vi dữ liệu một vai trò được phép nhìn thấy — khớp cột {@code sys.role.data_scope}.
 *
 * <p>Giá trị nhỏ hơn trong thứ tự khai báo có phạm vi rộng hơn; khi một người dùng có nhiều
 * vai trò thì lấy phạm vi rộng nhất.
 */
public enum DataScope {
    ALL,
    BRANCH,
    DEPARTMENT_TREE,
    DEPARTMENT,
    SELF;

    /** Phạm vi rộng hơn giữa hai giá trị. */
    public DataScope widest(DataScope other) {
        if (other == null) {
            return this;
        }
        return this.ordinal() <= other.ordinal() ? this : other;
    }
}
