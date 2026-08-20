package vn.cty.chamcong.config.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import vn.cty.chamcong.domain.exceptions.ExceptionOm;
import vn.cty.chamcong.domain.exceptions.ErrorMessageOm;

import java.util.Optional;

/** Truy cập thông tin người dùng hiện tại từ SecurityContext. */
public final class SecurityUtils {

    private SecurityUtils() {
    }

    public static Optional<AppUserPrincipal> currentPrincipal() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()
                || !(auth.getPrincipal() instanceof AppUserPrincipal principal)) {
            return Optional.empty();
        }
        return Optional.of(principal);
    }

    public static AppUserPrincipal requirePrincipal() {
        return currentPrincipal()
                .orElseThrow(() -> new ExceptionOm(ErrorMessageOm.TOKEN_INVALID));
    }

    public static Optional<Long> currentUserId() {
        return currentPrincipal().map(AppUserPrincipal::getUserId);
    }

    public static Optional<Long> currentEmployeeId() {
        return currentPrincipal().map(AppUserPrincipal::getEmployeeId);
    }

    public static boolean hasAuthority(String code) {
        return currentPrincipal()
                .map(p -> p.getAuthorityCodes().contains(code))
                .orElse(false);
    }
}
