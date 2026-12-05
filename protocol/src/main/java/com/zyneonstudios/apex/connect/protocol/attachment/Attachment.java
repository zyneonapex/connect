package com.zyneonstudios.apex.connect.protocol.attachment;

import java.time.Instant;
import java.util.UUID;

/**
 * Metadata of a file stored on the Apex server.
 *
 * @param id             id of the attachment
 * @param conversationId conversation the file was uploaded to
 * @param uploaderId     uploading user, {@code null} if the account was deleted
 * @param fileName       sanitized file name
 * @param contentType    media type derived from the file name
 * @param size           size in bytes
 * @param sha256         SHA-256 of the content, lowercase hex
 * @param status         storage status
 * @param verdict        result of the file check
 * @param createdAt      time of the upload
 * @param expiresAt      time the file is deleted
 */
public record Attachment(
        UUID id,
        UUID conversationId,
        UUID uploaderId,
        String fileName,
        String contentType,
        long size,
        String sha256,
        AttachmentStatus status,
        AttachmentVerdict verdict,
        Instant createdAt,
        Instant expiresAt) {
}
