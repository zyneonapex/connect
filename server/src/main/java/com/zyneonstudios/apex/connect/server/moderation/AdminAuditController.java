package com.zyneonstudios.apex.connect.server.moderation;

import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.zyneonstudios.apex.connect.protocol.moderation.AuditPage;

/**
 * Admin endpoint for reading the audit log.
 */
@RestController
@RequestMapping("/v1/admin/audit")
class AdminAuditController {

    /**
     * The audit log.
     */
    private final AuditLog auditLog;

    /**
     * Creates the controller.
     *
     * @param auditLog the audit log
     */
    AdminAuditController(AuditLog auditLog) {
        this.auditLog = auditLog;
    }

    /**
     * Reads a page of the audit log.
     *
     * @param before only entries older than this entry
     * @param limit  page size, at most 200
     * @return the page, newest first
     */
    @GetMapping
    AuditPage page(@RequestParam(required = false) UUID before, @RequestParam(defaultValue = "50") int limit) {
        return auditLog.page(before, limit);
    }
}
