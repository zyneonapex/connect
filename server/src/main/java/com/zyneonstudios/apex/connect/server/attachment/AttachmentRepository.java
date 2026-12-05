package com.zyneonstudios.apex.connect.server.attachment;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Collection;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.zyneonstudios.apex.connect.protocol.attachment.Attachment;
import com.zyneonstudios.apex.connect.protocol.attachment.AttachmentStatus;
import com.zyneonstudios.apex.connect.protocol.attachment.AttachmentVerdict;
import com.zyneonstudios.apex.connect.server.db.SqlTime;

/**
 * Database access for attachments. Methods used by chat, export and deletion are public.
 */
@Repository
public class AttachmentRepository {

    /**
     * Columns of {@code attachments}.
     */
    private static final String COLUMNS = """
            id, uploader_id, conversation_id, message_id, file_name, content_type, size_bytes, sha256, storage_key,
            status, verdict, created_at, expires_at""";

    /**
     * JDBC client for the Apex database.
     */
    private final JdbcClient jdbc;

    /**
     * Creates the repository.
     *
     * @param jdbc JDBC client for the Apex database
     */
    AttachmentRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Stores the metadata of a completely uploaded file.
     *
     * @param uploaderId     the uploader
     * @param conversationId the conversation
     * @param fileName       sanitized name
     * @param contentType    media type
     * @param size           size in bytes
     * @param sha256         hash of the content
     * @param storageKey     key in the blob store
     * @param now            time of the upload
     * @param expiresAt      time the file is deleted
     * @return the stored attachment
     */
    StoredAttachment insertReady(UUID uploaderId, UUID conversationId, String fileName, String contentType, long size,
                                 byte[] sha256, String storageKey, Instant now, Instant expiresAt) {
        return jdbc.sql("""
                        INSERT INTO attachments (uploader_id, conversation_id, file_name, content_type, size_bytes,
                                                 sha256, storage_key, status, created_at, expires_at)
                        VALUES (:uploader, :conversation, :name, :type, :size, :sha256, :key, 'ready', :now, :expires)
                        RETURNING
                        """ + COLUMNS)
                .param("uploader", uploaderId)
                .param("conversation", conversationId)
                .param("name", fileName)
                .param("type", contentType)
                .param("size", size)
                .param("sha256", sha256)
                .param("key", storageKey)
                .param("now", SqlTime.toSql(now))
                .param("expires", SqlTime.toSql(expiresAt))
                .query(AttachmentRepository::map)
                .single();
    }

    /**
     * Finds an attachment.
     *
     * @param id id of the attachment
     * @return the attachment, or empty if there is none
     */
    Optional<StoredAttachment> findById(UUID id) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM attachments WHERE id = :id")
                .param("id", id)
                .query(AttachmentRepository::map)
                .optional();
    }

    /**
     * Sums the sizes of a user's files that are still stored.
     *
     * @param uploaderId the uploader
     * @return total bytes
     */
    long activeBytes(UUID uploaderId) {
        return jdbc.sql("SELECT COALESCE(sum(size_bytes), 0) FROM attachments "
                        + "WHERE uploader_id = :uploader AND status <> 'deleted'")
                .param("uploader", uploaderId)
                .query(Long.class)
                .single();
    }

    /**
     * Attaches uploaded files to a message. Only own, ready, unattached files of the same
     * conversation that have not expired are attached.
     *
     * @param attachmentIds  the files
     * @param messageId      the message
     * @param uploaderId     the sender, who must be the uploader
     * @param conversationId the conversation of the message
     * @param now            current time
     * @return number of attached files
     */
    public int attach(Collection<UUID> attachmentIds, UUID messageId, UUID uploaderId, UUID conversationId,
                      Instant now) {
        return jdbc.sql("""
                        UPDATE attachments SET message_id = :message
                        WHERE id = ANY(:ids) AND uploader_id = :uploader AND conversation_id = :conversation
                          AND status = 'ready' AND message_id IS NULL AND expires_at > :now
                        """)
                .param("ids", attachmentIds.toArray(UUID[]::new))
                .param("message", messageId)
                .param("uploader", uploaderId)
                .param("conversation", conversationId)
                .param("now", SqlTime.toSql(now))
                .update();
    }

    /**
     * Loads the attachments of several messages.
     *
     * @param messageIds the messages
     * @return the attachments by message, oldest first
     */
    public Map<UUID, List<Attachment>> byMessages(Collection<UUID> messageIds) {
        if (messageIds.isEmpty()) {
            return Map.of();
        }
        return jdbc.sql("SELECT " + COLUMNS + " FROM attachments WHERE message_id = ANY(:ids) ORDER BY created_at, id")
                .param("ids", messageIds.toArray(UUID[]::new))
                .query(AttachmentRepository::map)
                .list()
                .stream()
                .collect(Collectors.groupingBy(StoredAttachment::messageId,
                        Collectors.mapping(StoredAttachment::attachment, Collectors.toList())));
    }

    /**
     * Lists the files uploaded by a user, for the data export.
     *
     * @param uploaderId the uploader
     * @return the attachments, oldest first
     */
    public List<Attachment> byUploader(UUID uploaderId) {
        return storedByUploader(uploaderId).stream().map(StoredAttachment::attachment).toList();
    }

    /**
     * Lists the stored files uploaded by a user.
     *
     * @param uploaderId the uploader
     * @return the attachments, oldest first
     */
    List<StoredAttachment> storedByUploader(UUID uploaderId) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM attachments WHERE uploader_id = :uploader ORDER BY created_at")
                .param("uploader", uploaderId)
                .query(AttachmentRepository::map)
                .list();
    }

    /**
     * Lists the stored files of a message.
     *
     * @param messageId the message
     * @return the attachments that are not deleted
     */
    List<StoredAttachment> storedByMessage(UUID messageId) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM attachments WHERE message_id = :message AND status <> 'deleted'")
                .param("message", messageId)
                .query(AttachmentRepository::map)
                .list();
    }

    /**
     * Lists expired files that are still stored.
     *
     * @param now   current time
     * @param limit maximum number of files
     * @return the attachments
     */
    List<StoredAttachment> expired(Instant now, int limit) {
        return jdbc.sql("SELECT " + COLUMNS
                        + " FROM attachments WHERE status <> 'deleted' AND expires_at <= :now LIMIT :limit")
                .param("now", SqlTime.toSql(now))
                .param("limit", limit)
                .query(AttachmentRepository::map)
                .list();
    }

    /**
     * Marks a file as deleted.
     *
     * @param id id of the attachment
     */
    void markDeleted(UUID id) {
        jdbc.sql("UPDATE attachments SET status = 'deleted' WHERE id = :id").param("id", id).update();
    }

    /**
     * Maps a row of {@code attachments}.
     *
     * @param rs     result set positioned on a row
     * @param rowNum number of the row
     * @return the attachment
     * @throws SQLException if a column cannot be read
     */
    private static StoredAttachment map(ResultSet rs, int rowNum) throws SQLException {
        Attachment attachment = new Attachment(
                rs.getObject("id", UUID.class),
                rs.getObject("conversation_id", UUID.class),
                rs.getObject("uploader_id", UUID.class),
                rs.getString("file_name"),
                rs.getString("content_type"),
                rs.getLong("size_bytes"),
                HexFormat.of().formatHex(rs.getBytes("sha256")),
                AttachmentStatus.fromCode(rs.getString("status")),
                AttachmentVerdict.fromCode(rs.getString("verdict")),
                SqlTime.read(rs, "created_at"),
                SqlTime.read(rs, "expires_at"));
        return new StoredAttachment(attachment, rs.getObject("message_id", UUID.class), rs.getString("storage_key"));
    }
}
