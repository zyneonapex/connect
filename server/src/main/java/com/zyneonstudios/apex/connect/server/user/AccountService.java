package com.zyneonstudios.apex.connect.server.user;

import java.io.IOException;
import java.io.OutputStream;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.zyneonstudios.apex.connect.server.auth.ApexPrincipal;
import com.zyneonstudios.apex.connect.server.auth.SessionRevocation;
import com.zyneonstudios.apex.connect.server.ratelimit.RateLimiter;
import com.zyneonstudios.apex.connect.server.ratelimit.RateLimits;

import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Data export and account deletion.
 */
@Service
class AccountService {

    /**
     * Logger of this class.
     */
    private static final Logger LOG = LoggerFactory.getLogger(AccountService.class);

    /**
     * Version of the export format.
     */
    private static final int EXPORT_FORMAT = 1;

    /**
     * The features' shares of personal data.
     */
    private final List<PersonalData> sections;

    /**
     * Database access for users.
     */
    private final UserRepository users;

    /**
     * Ends the sessions of a deleted account.
     */
    private final SessionRevocation sessionRevocation;

    /**
     * Limits exports per user.
     */
    private final RateLimiter rateLimiter;

    /**
     * Writes the export files, indented for readability.
     */
    private final JsonMapper json;

    /**
     * Application clock.
     */
    private final Clock clock;

    /**
     * Creates the service.
     *
     * @param sections          the features' shares of personal data
     * @param users             database access for users
     * @param sessionRevocation ends the sessions of a deleted account
     * @param rateLimiter       limits exports per user
     * @param json              JSON mapper of the application
     * @param clock             application clock
     */
    AccountService(List<PersonalData> sections, UserRepository users, SessionRevocation sessionRevocation,
                   RateLimiter rateLimiter, JsonMapper json, Clock clock) {
        this.sections = List.copyOf(sections);
        this.users = users;
        this.sessionRevocation = sessionRevocation;
        this.rateLimiter = rateLimiter;
        this.json = json.rebuild().enable(SerializationFeature.INDENT_OUTPUT).build();
        this.clock = clock;
    }

    /**
     * Checks the export rate limit before the response starts.
     *
     * @param actor the signed-in user
     */
    void checkExportAllowed(ApexPrincipal actor) {
        rateLimiter.consume(RateLimits.DATA_EXPORT, actor.userId().toString());
    }

    /**
     * Writes all personal data of a user as a ZIP of JSON files.
     *
     * @param userId the user
     * @param output target stream; not closed
     * @throws IOException if writing fails
     */
    void export(UUID userId, OutputStream output) throws IOException {
        ZipOutputStream zip = new ZipOutputStream(output);
        Map<String, Object> manifest = new LinkedHashMap<>();
        manifest.put("format", EXPORT_FORMAT);
        manifest.put("userId", userId.toString());
        manifest.put("exportedAt", clock.instant().toString());
        manifest.put("files", sections.stream().map(PersonalData::exportFileName).sorted().toList());
        write(zip, "export.json", manifest);
        for (PersonalData section : sections) {
            write(zip, section.exportFileName(), section.export(userId));
        }
        zip.finish();
    }

    /**
     * Deletes an account: every feature cleans up, all sessions end, then the user row is deleted.
     * Messages in other users' conversations stay without a sender ("deleted user"); bans and the
     * audit log keep the id.
     *
     * @param actor the signed-in user
     */
    void delete(ApexPrincipal actor) {
        UUID userId = actor.userId();
        for (PersonalData section : sections) {
            section.beforeAccountDeletion(userId);
        }
        sessionRevocation.revokeAllSessions(userId);
        users.delete(userId);
        LOG.info("Account {} deleted by its owner", userId);
    }

    /**
     * Writes one JSON file into the ZIP.
     *
     * @param zip  the ZIP stream
     * @param name file name
     * @param data content
     * @throws IOException if writing fails
     */
    private void write(ZipOutputStream zip, String name, Object data) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(json.writeValueAsBytes(data));
        zip.closeEntry();
    }
}
