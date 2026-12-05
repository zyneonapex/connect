package com.zyneonstudios.apex.connect.server.moderation;

import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.zyneonstudios.apex.connect.protocol.moderation.Report;
import com.zyneonstudios.apex.connect.server.user.PersonalData;

/**
 * Reports the user filed and bans against the user in the data export. Evidence snapshots are left
 * out because they contain other users' messages. Bans stay after account deletion so that a ban
 * cannot be evaded by deleting the account.
 */
@Component
class ModerationData implements PersonalData {

    /**
     * Database access for reports.
     */
    private final ReportRepository reports;

    /**
     * Database access for bans.
     */
    private final BanRepository bans;

    /**
     * Application clock.
     */
    private final Clock clock;

    /**
     * Creates the component.
     *
     * @param reports database access for reports
     * @param bans    database access for bans
     * @param clock   application clock
     */
    ModerationData(ReportRepository reports, BanRepository bans, Clock clock) {
        this.reports = reports;
        this.bans = bans;
        this.clock = clock;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String exportFileName() {
        return "moderation.json";
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Object export(UUID userId) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("reportsFiled", reports.findByReporter(userId).stream().map(ModerationData::withoutEvidence).toList());
        data.put("bans", bans.findByUser(userId, clock.instant()));
        return data;
    }

    /**
     * Removes the evidence snapshot from a report.
     *
     * @param report the report
     * @return the report without evidence
     */
    private static Report withoutEvidence(Report report) {
        return new Report(report.id(), report.reporterId(), report.reportedUserId(), report.conversationId(),
                report.reason(), report.comment(), report.status(), report.createdAt(), report.resolvedAt(),
                report.resolvedBy(), report.resolutionNote(), null);
    }
}
