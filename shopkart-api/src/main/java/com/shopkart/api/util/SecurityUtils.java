package com.shopkart.api.util;

import com.shopkart.api.entity.Role;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

/** Small helpers for reading roles from the authenticated principal. */
public final class SecurityUtils {

    private static final String ROLE_PREFIX = "ROLE_";

    private SecurityUtils() {
    }

    public static boolean isAdmin(UserDetails user) {
        return hasRole(user, Role.ADMIN);
    }

    public static boolean hasRole(UserDetails user, Role role) {
        String authority = ROLE_PREFIX + role.name();
        return user.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(authority::equals);
    }

    /** "ROLE_ADMIN" -> "ADMIN". Returns null if the user has no role. */
    public static String primaryRole(UserDetails user) {
        return user.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(a -> a.startsWith(ROLE_PREFIX))
                .map(a -> a.substring(ROLE_PREFIX.length()))
                .findFirst()
                .orElse(null);
    }
}
