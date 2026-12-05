package com.zyneonstudios.apex.connect.server.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderNotFoundException;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;

import com.zyneonstudios.apex.connect.protocol.error.ErrorCode;
import com.zyneonstudios.apex.connect.server.auth.AccessTokenService;
import com.zyneonstudios.apex.connect.server.auth.BearerTokenAuthenticationFilter;
import com.zyneonstudios.apex.connect.server.error.ProblemResponseWriter;

/**
 * Spring Security configuration.
 * <p>
 * The server is stateless and authenticates with opaque bearer tokens. Every endpoint is denied
 * unless it is listed here explicitly.
 */
@Configuration(proxyBeanMethods = false)
class SecurityConfiguration {

    /**
     * Creates the configuration. Only used by Spring.
     */
    SecurityConfiguration() {
    }

    /**
     * Builds the filter chain for all HTTP and WebSocket requests.
     *
     * @param http         Spring Security builder
     * @param accessTokens resolves access tokens
     * @param problems     writes problem responses for authentication and access errors
     * @return the configured filter chain
     * @throws Exception if the configuration cannot be built
     */
    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, AccessTokenService accessTokens,
                                            ProblemResponseWriter problems) throws Exception {
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .addFilterBefore(new BearerTokenAuthenticationFilter(accessTokens), AnonymousAuthenticationFilter.class)
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint((request, response, exception) -> problems.write(response,
                                HttpStatus.UNAUTHORIZED, ErrorCode.UNAUTHORIZED, "A valid access token is required."))
                        .accessDeniedHandler((request, response, exception) -> problems.write(response,
                                HttpStatus.FORBIDDEN, ErrorCode.FORBIDDEN, "Access denied.")))
                .headers(headers -> headers
                        .httpStrictTransportSecurity(hsts -> hsts.includeSubDomains(true)))
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
                        .requestMatchers("/error").permitAll()
                        .requestMatchers(HttpMethod.POST,
                                "/v1/auth/challenge", "/v1/auth/verify", "/v1/auth/refresh", "/v1/auth/logout")
                        .permitAll()
                        .requestMatchers(HttpMethod.GET, "/v1/attachments/*/preview").permitAll()
                        .requestMatchers("/v1/admin/**").hasRole("ADMIN")
                        .requestMatchers("/v1/mod/**").hasRole("MODERATOR")
                        .requestMatchers("/v1/**").authenticated()
                        .anyRequest().denyAll())
                .build();
    }

    /**
     * Disables Spring Boot's default user with a generated password. Apex Connect has no
     * username/password authentication.
     *
     * @return an authentication manager that rejects every authentication request
     */
    @Bean
    AuthenticationManager authenticationManager() {
        return authentication -> {
            throw new ProviderNotFoundException("Password authentication is not supported.");
        };
    }
}
