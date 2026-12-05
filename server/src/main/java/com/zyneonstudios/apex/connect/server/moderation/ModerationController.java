package com.zyneonstudios.apex.connect.server.moderation;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.zyneonstudios.apex.connect.protocol.moderation.Ban;
import com.zyneonstudios.apex.connect.protocol.moderation.BanLiftRequest;
import com.zyneonstudios.apex.connect.protocol.moderation.BanList;
import com.zyneonstudios.apex.connect.protocol.moderation.BanRequest;
import com.zyneonstudios.apex.connect.protocol.moderation.Report;
import com.zyneonstudios.apex.connect.protocol.moderation.ReportList;
import com.zyneonstudios.apex.connect.protocol.moderation.ReportResolution;
import com.zyneonstudios.apex.connect.protocol.moderation.ReportStatus;
import com.zyneonstudios.apex.connect.server.auth.ApexPrincipal;
import com.zyneonstudios.apex.connect.server.error.ApexException;

/**
 * Moderator endpoints for bans and reports. Access requires the {@code moderator} or
 * {@code admin} role.
 */
@RestController
@RequestMapping("/v1/mod")
class ModerationController {

    /**
     * Ban management.
     */
    private final Bans bans;

    /**
     * Report handling.
     */
    private final Reports reports;

    /**
     * Creates the controller.
     *
     * @param bans    ban management
     * @param reports report handling
     */
    ModerationController(Bans bans, Reports reports) {
        this.bans = bans;
        this.reports = reports;
    }

    /**
     * Lists reports.
     *
     * @param status status filter, {@code open} by default
     * @param limit  page size, at most 200
     * @return the reports, oldest first
     */
    @GetMapping("/reports")
    ReportList reports(@RequestParam(defaultValue = "open") String status,
                       @RequestParam(defaultValue = "50") int limit) {
        ReportStatus parsed = ReportStatus.fromCode(status);
        if (parsed == null) {
            throw ApexException.invalidRequest("Unknown status.");
        }
        return new ReportList(reports.list(parsed, limit));
    }

    /**
     * Loads one report with its evidence.
     *
     * @param reportId id of the report
     * @return the report
     */
    @GetMapping("/reports/{reportId}")
    Report report(@PathVariable UUID reportId) {
        return reports.get(reportId);
    }

    /**
     * Resolves or dismisses a report.
     *
     * @param actor      the moderator
     * @param reportId   id of the report
     * @param resolution the decision
     * @return the report after the change
     */
    @PostMapping("/reports/{reportId}/resolve")
    Report resolve(@AuthenticationPrincipal ApexPrincipal actor, @PathVariable UUID reportId,
                   @RequestBody(required = false) ReportResolution resolution) {
        return reports.resolve(actor, reportId, resolution);
    }

    /**
     * Lists bans.
     *
     * @param userId optional account; without it, all currently active bans are listed
     * @return the bans
     */
    @GetMapping("/bans")
    BanList list(@RequestParam(required = false) UUID userId) {
        return new BanList(bans.list(userId));
    }

    /**
     * Bans an account and ends all of its sessions.
     *
     * @param actor   the moderator
     * @param request the ban request
     * @return the new ban
     */
    @PostMapping("/bans")
    @ResponseStatus(HttpStatus.CREATED)
    Ban ban(@AuthenticationPrincipal ApexPrincipal actor, @RequestBody BanRequest request) {
        return bans.ban(actor, request);
    }

    /**
     * Lifts a ban.
     *
     * @param actor   the moderator
     * @param banId   id of the ban
     * @param request optional body with a reason
     * @return the ban after lifting
     */
    @PostMapping("/bans/{banId}/lift")
    Ban lift(@AuthenticationPrincipal ApexPrincipal actor, @PathVariable UUID banId,
             @RequestBody(required = false) BanLiftRequest request) {
        return bans.lift(actor, banId, request == null ? null : request.reason());
    }
}
