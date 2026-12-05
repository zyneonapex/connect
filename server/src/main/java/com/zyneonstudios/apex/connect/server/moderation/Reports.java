package com.zyneonstudios.apex.connect.server.moderation;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.zyneonstudios.apex.connect.protocol.chat.Message;
import com.zyneonstudios.apex.connect.protocol.error.ErrorCode;
import com.zyneonstudios.apex.connect.protocol.moderation.Report;
import com.zyneonstudios.apex.connect.protocol.moderation.ReportCreate;
import com.zyneonstudios.apex.connect.protocol.moderation.ReportEvidence;
import com.zyneonstudios.apex.connect.protocol.moderation.ReportReceipt;
import com.zyneonstudios.apex.connect.protocol.moderation.ReportResolution;
import com.zyneonstudios.apex.connect.protocol.moderation.ReportStatus;
import com.zyneonstudios.apex.connect.protocol.user.UserProfile;
import com.zyneonstudios.apex.connect.server.auth.ApexPrincipal;
import com.zyneonstudios.apex.connect.server.chat.ChatRepository;
import com.zyneonstudios.apex.connect.server.chat.MessageRow;
import com.zyneonstudios.apex.connect.server.chat.MessageViews;
import com.zyneonstudios.apex.connect.server.error.ApexException;
import com.zyneonstudios.apex.connect.server.ratelimit.RateLimiter;
import com.zyneonstudios.apex.connect.server.ratelimit.RateLimits;
import com.zyneonstudios.apex.connect.server.user.UserRecord;
import com.zyneonstudios.apex.connect.server.user.UserRepository;

/**
 * Creates reports with an evidence snapshot and lets moderators handle them.
 */
@Service
class Reports {

    /**
     * Maximum length of a comment or resolution note.
     */
    private static final int MAX_TEXT_LENGTH = 1000;

    /**
     * Maximum number of reported messages per report.
     */
    private static final int MAX_MESSAGES = 20;

    /**
     * Number of newest messages stored as context.
     */
    private static final int CONTEXT_SIZE = 30;

    /**
     * Maximum number of reports per list request.
     */
    private static final int MAX_LIST_SIZE = 200;

    /**
     * Database access for reports.
     */
    private final ReportRepository repository;

    /**
     * Messages and memberships.
     */
    private final ChatRepository chat;

    /**
     * Builds messages with attachments.
     */
    private final MessageViews views;

    /**
     * Database access for users.
     */
    private final UserRepository users;

    /**
     * Records resolutions.
     */
    private final AuditLog auditLog;

    /**
     * Limits reports per user.
     */
    private final RateLimiter rateLimiter;

    /**
     * Runs database work in transactions.
     */
    private final TransactionTemplate transactions;

    /**
     * Application clock.
     */
    private final Clock clock;

    /**
     * Creates the service.
     *
     * @param repository   database access for reports
     * @param chat         messages and memberships
     * @param views        builds messages with attachments
     * @param users        database access for users
     * @param auditLog     records resolutions
     * @param rateLimiter  limits reports per user
     * @param transactions runs database work in transactions
     * @param clock        application clock
     */
    Reports(ReportRepository repository, ChatRepository chat, MessageViews views, UserRepository users,
            AuditLog auditLog,
            RateLimiter rateLimiter, TransactionTemplate transactions, Clock clock) {
        this.repository = repository;
        this.chat = chat;
        this.views = views;
        this.users = users;
        this.auditLog = auditLog;
        this.rateLimiter = rateLimiter;
        this.transactions = transactions;
        this.clock = clock;
    }

    /**
     * Stores a report. Reported messages must belong to a conversation of the reporter; the newest
     * messages of that conversation are stored as context.
     *
     * @param actor   the reporter
     * @param request the report
     * @return the receipt
     */
    ReportReceipt create(ApexPrincipal actor, ReportCreate request) {
        if (request == null || request.userId() == null || request.reason() == null) {
            throw ApexException.invalidRequest("userId and a known reason are required.");
        }
        if (request.userId().equals(actor.userId())) {
            throw ApexException.invalidRequest("You cannot report yourself.");
        }
        String comment = optionalText(request.comment(), "comment");
        List<UUID> messageIds = request.messageIds() == null ? List.of()
                : List.copyOf(new LinkedHashSet<>(request.messageIds()));
        if (messageIds.size() > MAX_MESSAGES) {
            throw ApexException.invalidRequest("At most " + MAX_MESSAGES + " messages can be reported.");
        }
        if (!messageIds.isEmpty() && request.conversationId() == null) {
            throw ApexException.invalidRequest("conversationId is required when messages are reported.");
        }
        rateLimiter.consume(RateLimits.REPORT, actor.userId().toString());
        users.findById(request.userId()).orElseThrow(() -> ApexException.notFound("User not found."));

        List<MessageRow> reported = List.of();
        List<MessageRow> context = List.of();
        if (request.conversationId() != null) {
            if (!chat.memberIds(request.conversationId()).contains(actor.userId())) {
                throw ApexException.notFound("Conversation not found.");
            }
            reported = chat.findMessages(request.conversationId(), messageIds);
            if (reported.size() != messageIds.size()) {
                throw ApexException.invalidRequest("All reported messages must belong to the conversation.");
            }
            context = new ArrayList<>(chat.before(request.conversationId(), Long.MAX_VALUE, CONTEXT_SIZE));
            Collections.reverse(context);
        }
        ReportEvidence evidence = evidence(actor.userId(), request.userId(), reported, context);
        Instant now = clock.instant();
        UUID id = repository.insert(actor.userId(), request.userId(), request.conversationId(), request.reason(),
                comment, evidence, now);
        return new ReportReceipt(id, now);
    }

    /**
     * Lists reports for moderators.
     *
     * @param status status filter
     * @param limit  page size
     * @return the reports, oldest first
     */
    List<Report> list(ReportStatus status, int limit) {
        if (limit < 1 || limit > MAX_LIST_SIZE) {
            throw ApexException.invalidRequest("limit must be 1 to " + MAX_LIST_SIZE + ".");
        }
        return repository.findByStatus(status == null ? ReportStatus.OPEN : status, limit);
    }

    /**
     * Loads one report.
     *
     * @param id id of the report
     * @return the report
     */
    Report get(UUID id) {
        return repository.findById(id).orElseThrow(() -> ApexException.notFound("Report not found."));
    }

    /**
     * Resolves or dismisses an open report and records it in the audit log.
     *
     * @param actor      the moderator
     * @param id         id of the report
     * @param resolution the decision
     * @return the report after the change
     */
    Report resolve(ApexPrincipal actor, UUID id, ReportResolution resolution) {
        if (resolution == null
                || (resolution.status() != ReportStatus.RESOLVED && resolution.status() != ReportStatus.DISMISSED)) {
            throw ApexException.invalidRequest("status must be resolved or dismissed.");
        }
        String note = optionalText(resolution.note(), "note");
        Instant now = clock.instant();
        return transactions.execute(status -> {
            Report report = get(id);
            if (!repository.resolve(id, resolution.status(), note, actor.userId(), now)) {
                throw new ApexException(HttpStatus.CONFLICT, ErrorCode.CONFLICT, "The report was already handled.");
            }
            Map<String, Object> details = new LinkedHashMap<>();
            details.put("reportId", id.toString());
            details.put("status", resolution.status().code());
            if (note != null) {
                details.put("note", note);
            }
            auditLog.record(actor.userId(), "report." + resolution.status().code(), "user",
                    report.reportedUserId(), details);
            return repository.findById(id).orElseThrow();
        });
    }

    /**
     * Builds the evidence snapshot.
     *
     * @param reporterId reporting user
     * @param reportedId reported user
     * @param reported   reported messages
     * @param context    newest messages of the conversation
     * @return the snapshot
     */
    private ReportEvidence evidence(UUID reporterId, UUID reportedId, List<MessageRow> reported,
                                    List<MessageRow> context) {
        Set<UUID> userIds = new LinkedHashSet<>(List.of(reporterId, reportedId));
        reported.forEach(row -> addSender(userIds, row));
        context.forEach(row -> addSender(userIds, row));
        Map<UUID, UserRecord> profiles = users.findAllById(userIds);
        List<UserProfile> userProfiles = userIds.stream()
                .map(profiles::get)
                .filter(Objects::nonNull)
                .map(UserRecord::toProfile)
                .toList();
        return new ReportEvidence(messages(reported), messages(context), userProfiles);
    }

    /**
     * Adds the sender of a message to a set if there is one.
     *
     * @param userIds the set
     * @param row     the message
     */
    private static void addSender(Set<UUID> userIds, MessageRow row) {
        if (row.senderId() != null) {
            userIds.add(row.senderId());
        }
    }

    /**
     * Converts messages with attachments, without client nonces.
     *
     * @param rows the messages
     * @return the converted messages
     */
    private List<Message> messages(List<MessageRow> rows) {
        return views.view(rows, null);
    }

    /**
     * Validates an optional free text.
     *
     * @param text  the text, may be {@code null}
     * @param field name of the field for the error message
     * @return the trimmed text, or {@code null} if empty
     */
    private static String optionalText(String text, String field) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String cleaned = text.strip();
        if (cleaned.length() > MAX_TEXT_LENGTH) {
            throw ApexException.invalidRequest(field + " must be at most " + MAX_TEXT_LENGTH + " characters.");
        }
        return cleaned;
    }
}
