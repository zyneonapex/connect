package com.zyneonstudios.apex.connect.server.user;

import java.io.IOException;

import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.zyneonstudios.apex.connect.server.auth.ApexPrincipal;

/**
 * Data export and account deletion of the signed-in user.
 */
@RestController
@RequestMapping("/v1/me")
class AccountController {

    /**
     * Data export and account deletion.
     */
    private final AccountService accounts;

    /**
     * Creates the controller.
     *
     * @param accounts data export and account deletion
     */
    AccountController(AccountService accounts) {
        this.accounts = accounts;
    }

    /**
     * Exports all personal data as a ZIP of JSON files, written directly into the response.
     *
     * @param actor    the signed-in user
     * @param response the response to write the ZIP into
     * @throws IOException if writing fails
     */
    @PostMapping("/export")
    void export(@AuthenticationPrincipal ApexPrincipal actor, HttpServletResponse response) throws IOException {
        accounts.checkExportAllowed(actor);
        response.setContentType("application/zip");
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.attachment().filename("apex-connect-export.zip").build().toString());
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        accounts.export(actor.userId(), response.getOutputStream());
        response.flushBuffer();
    }

    /**
     * Deletes the account of the signed-in user and ends all sessions.
     *
     * @param actor the signed-in user
     */
    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@AuthenticationPrincipal ApexPrincipal actor) {
        accounts.delete(actor);
    }
}
