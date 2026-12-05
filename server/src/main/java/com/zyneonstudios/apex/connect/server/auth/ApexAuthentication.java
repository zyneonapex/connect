package com.zyneonstudios.apex.connect.server.auth;

import java.util.List;

import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import com.zyneonstudios.apex.connect.protocol.user.UserRole;

/**
 * Spring Security authentication for a request with a valid access token.
 */
final class ApexAuthentication extends AbstractAuthenticationToken {

    /**
     * The authenticated caller.
     */
    private final ApexPrincipal principal;

    /**
     * Creates an authenticated token. The authorities are {@code ROLE_USER} plus
     * {@code ROLE_MODERATOR} and {@code ROLE_ADMIN} depending on the role.
     *
     * @param principal the authenticated caller
     */
    ApexAuthentication(ApexPrincipal principal) {
        super(authorities(principal.role()));
        this.principal = principal;
        setAuthenticated(true);
    }

    /**
     * Derives the granted authorities from a role.
     *
     * @param role the user's role
     * @return the granted authorities
     */
    private static List<SimpleGrantedAuthority> authorities(UserRole role) {
        return switch (role) {
            case ADMIN -> List.of(new SimpleGrantedAuthority("ROLE_USER"),
                    new SimpleGrantedAuthority("ROLE_MODERATOR"), new SimpleGrantedAuthority("ROLE_ADMIN"));
            case MODERATOR -> List.of(new SimpleGrantedAuthority("ROLE_USER"),
                    new SimpleGrantedAuthority("ROLE_MODERATOR"));
            case USER -> List.of(new SimpleGrantedAuthority("ROLE_USER"));
        };
    }

    /**
     * Returns the authenticated caller.
     *
     * @return the principal
     */
    @Override
    public ApexPrincipal getPrincipal() {
        return principal;
    }

    /**
     * Returns no credentials; the access token is never kept after authentication.
     *
     * @return an empty string
     */
    @Override
    public Object getCredentials() {
        return "";
    }
}
