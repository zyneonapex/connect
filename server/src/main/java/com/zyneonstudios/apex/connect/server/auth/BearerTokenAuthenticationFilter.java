package com.zyneonstudios.apex.connect.server.auth;

import java.io.IOException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpHeaders;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Authenticates requests that carry an {@code Authorization: Bearer} access token.
 * <p>
 * Requests without a valid token stay anonymous; the authorization rules then decide whether
 * that is allowed. This filter is added to the security chain only and is deliberately not a
 * Spring bean, so it is not registered a second time as a servlet filter.
 */
public final class BearerTokenAuthenticationFilter extends OncePerRequestFilter {

    /**
     * Scheme prefix of the authorization header.
     */
    private static final String BEARER_PREFIX = "Bearer ";

    /**
     * Resolves access tokens.
     */
    private final AccessTokenService accessTokens;

    /**
     * Strategy for storing the security context.
     */
    private final SecurityContextHolderStrategy contextHolder = SecurityContextHolder.getContextHolderStrategy();

    /**
     * Creates the filter.
     *
     * @param accessTokens resolves access tokens
     */
    public BearerTokenAuthenticationFilter(AccessTokenService accessTokens) {
        this.accessTokens = accessTokens;
    }

    /**
     * Authenticates the request if it carries a valid access token.
     *
     * @param request     the request
     * @param response    the response
     * @param filterChain the remaining filter chain
     * @throws ServletException if a later filter fails
     * @throws IOException      if a later filter fails
     */
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
            accessTokens.authenticate(header.substring(BEARER_PREFIX.length()).strip()).ifPresent(principal -> {
                SecurityContext context = contextHolder.createEmptyContext();
                context.setAuthentication(new ApexAuthentication(principal));
                contextHolder.setContext(context);
            });
        }
        filterChain.doFilter(request, response);
    }
}
