package com.zyneonstudios.apex.connect.server.auth;

import java.util.UUID;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.zyneonstudios.apex.connect.protocol.auth.ChallengeRequest;
import com.zyneonstudios.apex.connect.protocol.auth.ChallengeResponse;
import com.zyneonstudios.apex.connect.protocol.auth.LogoutRequest;
import com.zyneonstudios.apex.connect.protocol.auth.RefreshRequest;
import com.zyneonstudios.apex.connect.protocol.auth.SessionList;
import com.zyneonstudios.apex.connect.protocol.auth.TokenResponse;
import com.zyneonstudios.apex.connect.protocol.auth.VerifyRequest;

/**
 * Authentication endpoints.
 */
@RestController
@RequestMapping("/v1/auth")
class AuthController {

    /**
     * Login, refresh, logout and sessions.
     */
    private final AuthService authService;

    /**
     * Creates the controller.
     *
     * @param authService login, refresh, logout and sessions
     */
    AuthController(AuthService authService) {
        this.authService = authService;
    }

    /**
     * Starts a login.
     *
     * @param request     the challenge request
     * @param httpRequest the HTTP request, for the client IP
     * @return the challenge
     */
    @PostMapping("/challenge")
    ChallengeResponse challenge(@RequestBody ChallengeRequest request, HttpServletRequest httpRequest) {
        return authService.challenge(request, httpRequest.getRemoteAddr());
    }

    /**
     * Completes a login.
     *
     * @param request     the verify request
     * @param httpRequest the HTTP request, for the client IP
     * @return tokens for the new session
     */
    @PostMapping("/verify")
    TokenResponse verify(@RequestBody VerifyRequest request, HttpServletRequest httpRequest) {
        return authService.verify(request, httpRequest.getRemoteAddr());
    }

    /**
     * Exchanges a refresh token for new tokens.
     *
     * @param request     the refresh request
     * @param httpRequest the HTTP request, for the client IP
     * @return the new tokens
     */
    @PostMapping("/refresh")
    TokenResponse refresh(@RequestBody RefreshRequest request, HttpServletRequest httpRequest) {
        return authService.refresh(request, httpRequest.getRemoteAddr());
    }

    /**
     * Ends the session of a refresh token.
     *
     * @param request     the logout request
     * @param httpRequest the HTTP request, for the client IP
     * @return {@code 204} in every case
     */
    @PostMapping("/logout")
    ResponseEntity<Void> logout(@RequestBody LogoutRequest request, HttpServletRequest httpRequest) {
        authService.logout(request, httpRequest.getRemoteAddr());
        return ResponseEntity.noContent().build();
    }

    /**
     * Lists the caller's active sessions.
     *
     * @param principal the caller
     * @return the sessions
     */
    @GetMapping("/sessions")
    SessionList sessions(@AuthenticationPrincipal ApexPrincipal principal) {
        return authService.sessions(principal);
    }

    /**
     * Ends one of the caller's sessions.
     *
     * @param principal the caller
     * @param sessionId id of the session
     * @return {@code 204} on success
     */
    @DeleteMapping("/sessions/{sessionId}")
    ResponseEntity<Void> endSession(@AuthenticationPrincipal ApexPrincipal principal,
                                    @PathVariable UUID sessionId) {
        authService.endSession(principal, sessionId);
        return ResponseEntity.noContent().build();
    }
}
