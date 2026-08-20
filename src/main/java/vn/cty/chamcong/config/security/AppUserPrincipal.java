package vn.cty.chamcong.config.security;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import vn.cty.chamcong.domain.enums.DataScope;

/**
 * Người dùng đã đăng nhập, kèm thông tin cần cho việc lọc phạm vi dữ liệu.
 */
public class AppUserPrincipal implements UserDetails {

    private final Long userId;
    private final String username;
    private final String password;
    private final Long employeeId;
    private final Long departmentId;
    private final String departmentPath;
    private final Long branchId;
    private final DataScope dataScope;
    private final Set<String> authorities;
    private final boolean enabled;
    private final boolean accountNonLocked;

    public AppUserPrincipal(Long userId, String username, String password, Long employeeId,
                            Long departmentId, String departmentPath, Long branchId,
                            DataScope dataScope, Set<String> authorities,
                            boolean enabled, boolean accountNonLocked) {
        this.userId = userId;
        this.username = username;
        this.password = password;
        this.employeeId = employeeId;
        this.departmentId = departmentId;
        this.departmentPath = departmentPath;
        this.branchId = branchId;
        this.dataScope = dataScope == null ? DataScope.SELF : dataScope;
        this.authorities = authorities == null ? Set.of() : Set.copyOf(authorities);
        this.enabled = enabled;
        this.accountNonLocked = accountNonLocked;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return authorities.stream()
                .map(SimpleGrantedAuthority::new)
                .collect(Collectors.toList());
    }

    @Override
    public String getPassword() {
        return password;
    }

    @Override
    public String getUsername() {
        return username;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return accountNonLocked;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }

    public Long getUserId() {
        return userId;
    }

    public Long getEmployeeId() {
        return employeeId;
    }

    public Long getDepartmentId() {
        return departmentId;
    }

    public String getDepartmentPath() {
        return departmentPath;
    }

    public Long getBranchId() {
        return branchId;
    }

    public DataScope getDataScope() {
        return dataScope;
    }

    public Set<String> getAuthorityCodes() {
        return authorities;
    }

    public List<String> getRoles() {
        return authorities.stream().filter(a -> a.startsWith("ROLE_")).toList();
    }
}
