package com.zyneonstudios.apex.connect.server.moderation;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.zyneonstudios.apex.connect.protocol.moderation.ReportCreate;
import com.zyneonstudios.apex.connect.protocol.moderation.ReportReceipt;
import com.zyneonstudios.apex.connect.server.auth.ApexPrincipal;

/**
 * Endpoint for users to report other users.
 */
@RestController
class ReportController {

    /**
     * Report handling.
     */
    private final Reports reports;

    /**
     * Creates the controller.
     *
     * @param reports report handling
     */
    ReportController(Reports reports) {
        this.reports = reports;
    }

    /**
     * Reports a user, optionally with messages of a shared conversation.
     *
     * @param actor   the reporter
     * @param request the report
     * @return the receipt
     */
    @PostMapping("/v1/reports")
    @ResponseStatus(HttpStatus.CREATED)
    ReportReceipt create(@AuthenticationPrincipal ApexPrincipal actor,
                         @RequestBody(required = false) ReportCreate request) {
        return reports.create(actor, request);
    }
}
