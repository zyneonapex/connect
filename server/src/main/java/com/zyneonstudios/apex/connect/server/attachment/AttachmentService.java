package com.zyneonstudios.apex.connect.server.attachment;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.zyneonstudios.apex.connect.protocol.attachment.Attachment;
import com.zyneonstudios.apex.connect.protocol.attachment.AttachmentStatus;
import com.zyneonstudios.apex.connect.protocol.attachment.AttachmentVerdict;
import com.zyneonstudios.apex.connect.protocol.attachment.SignedLink;
import com.zyneonstudios.apex.connect.protocol.error.ErrorCode;
import com.zyneonstudios.apex.connect.server.auth.ApexPrincipal;
import com.zyneonstudios.apex.connect.server.chat.ChatRepository;
import com.zyneonstudios.apex.connect.server.chat.ChatService;
import com.zyneonstudios.apex.connect.server.config.ApexProperties;
import com.zyneonstudios.apex.connect.server.error.ApexException;
import com.zyneonstudios.apex.connect.server.ratelimit.RateLimiter;
import com.zyneonstudios.apex.connect.server.ratelimit.RateLimits;

/**
 * Uploads, downloads and preview links of attachments.
 * <p>
 * Uploads are streamed into a temporary file while the size is enforced and the SHA-256 is
 * computed; only a complete, matching upload is stored.
 */
@Service
class AttachmentService {

    /**
     * Logger of this class.
     */
    private static final Logger LOG = LoggerFactory.getLogger(AttachmentService.class);

    /**
     * Layout of the date directories of storage keys.
     */
    private static final DateTimeFormatter KEY_DATE = DateTimeFormatter.ofPattern("yyyy/MM/dd").withZone(ZoneOffset.UTC);

    /**
     * Database access for attachments.
     */
    private final AttachmentRepository repository;

    /**
     * File storage.
     */
    private final BlobStore blobs;

    /**
     * Signs preview links.
     */
    private final LinkSigner signer;

    /**
     * Memberships of conversations.
     */
    private final ChatRepository chatRepository;

    /**
     * The friends-only rule for sending.
     */
    private final ChatService chat;

    /**
     * Limits uploads per user.
     */
    private final RateLimiter rateLimiter;

    /**
     * Server configuration.
     */
    private final ApexProperties properties;

    /**
     * Application clock.
     */
    private final Clock clock;

    /**
     * Creates the service.
     *
     * @param repository     database access for attachments
     * @param blobs          file storage
     * @param signer         signs preview links
     * @param chatRepository memberships of conversations
     * @param chat           the friends-only rule for sending
     * @param rateLimiter    limits uploads per user
     * @param properties     server configuration
     * @param clock          application clock
     */
    AttachmentService(AttachmentRepository repository, BlobStore blobs, LinkSigner signer, ChatRepository chatRepository,
                      ChatService chat, RateLimiter rateLimiter, ApexProperties properties, Clock clock) {
        this.repository = repository;
        this.blobs = blobs;
        this.signer = signer;
        this.chatRepository = chatRepository;
        this.chat = chat;
        this.rateLimiter = rateLimiter;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * Stores an uploaded file.
     *
     * @param actor          the uploader
     * @param conversationId conversation the file is meant for
     * @param encodedName    percent-encoded file name from the header
     * @param sha256Hex      expected SHA-256 from the header
     * @param declaredSize   {@code Content-Length} of the request, or -1
     * @param body           the request body
     * @return the stored attachment
     */
    Attachment upload(ApexPrincipal actor, UUID conversationId, String encodedName, String sha256Hex,
                      long declaredSize, InputStream body) {
        String fileName = FileNames.sanitize(encodedName);
        if (fileName == null) {
            throw ApexException.invalidRequest("A valid file name is required.");
        }
        byte[] expectedHash = parseHash(sha256Hex);
        if (declaredSize <= 0) {
            throw new ApexException(HttpStatus.LENGTH_REQUIRED, ErrorCode.INVALID_REQUEST,
                    "Content-Length is required and must be positive.");
        }
        long maxSize = properties.attachments().maxSize().toBytes();
        if (declaredSize > maxSize) {
            throw new ApexException(HttpStatus.CONTENT_TOO_LARGE, ErrorCode.FILE_TOO_LARGE,
                    "Files may be at most " + maxSize + " bytes.");
        }
        if (FileNames.blocked(fileName)) {
            throw new ApexException(HttpStatus.UNPROCESSABLE_CONTENT, ErrorCode.FILE_TYPE_BLOCKED,
                    "This file type is not allowed.");
        }
        chat.otherMembersIfCanSend(actor.userId(), conversationId);
        rateLimiter.consume(RateLimits.UPLOAD, actor.userId().toString());
        if (repository.activeBytes(actor.userId()) + declaredSize > properties.attachments().userQuota().toBytes()) {
            throw new ApexException(HttpStatus.CONTENT_TOO_LARGE, ErrorCode.QUOTA_EXCEEDED,
                    "Your stored files would exceed the quota.");
        }
        requireFreeSpace(declaredSize);

        Instant now = clock.instant();
        String key = KEY_DATE.format(now) + "/" + UUID.randomUUID();
        MessageDigest digest = sha256();
        LimitedInputStream limited = new LimitedInputStream(new DigestInputStream(body, digest), declaredSize);
        try {
            blobs.put(key, limited);
        } catch (IOException e) {
            if (limited.exceeded()) {
                throw ApexException.invalidRequest("The body is longer than Content-Length.");
            }
            throw ApexException.invalidRequest("The upload was interrupted.");
        }
        byte[] actualHash = digest.digest();
        if (limited.count() != declaredSize || !MessageDigest.isEqual(expectedHash, actualHash)) {
            deleteQuietly(key);
            throw ApexException.invalidRequest("The content does not match Content-Length and "
                    + "X-Apex-Sha256.");
        }
        try {
            return repository.insertReady(actor.userId(), conversationId, fileName, FileNames.contentType(fileName),
                    declaredSize, actualHash, key, now, now.plus(properties.attachments().retention())).attachment();
        } catch (RuntimeException e) {
            deleteQuietly(key);
            throw e;
        }
    }

    /**
     * Opens an attachment for a member of its conversation.
     *
     * @param actor        the downloading user
     * @param attachmentId the attachment
     * @return the attachment and its content
     */
    Download download(ApexPrincipal actor, UUID attachmentId) {
        StoredAttachment stored = repository.findById(attachmentId)
                .filter(a -> chatRepository.memberIds(a.attachment().conversationId()).contains(actor.userId()))
                .orElseThrow(AttachmentService::notFound);
        return open(stored);
    }

    /**
     * Creates a short-lived preview link for an image attachment.
     *
     * @param actor        a member of the conversation
     * @param attachmentId the attachment
     * @return the signed link
     */
    SignedLink link(ApexPrincipal actor, UUID attachmentId) {
        StoredAttachment stored = repository.findById(attachmentId)
                .filter(a -> chatRepository.memberIds(a.attachment().conversationId()).contains(actor.userId()))
                .orElseThrow(AttachmentService::notFound);
        requireAvailable(stored);
        if (!FileNames.PREVIEW_TYPES.contains(stored.attachment().contentType())) {
            throw ApexException.invalidRequest("Preview links are only available for images.");
        }
        Instant expiresAt = clock.instant().plus(properties.attachments().linkTtl());
        String path = "/v1/attachments/" + attachmentId + "/preview?expires=" + expiresAt.getEpochSecond()
                + "&sig=" + signer.sign(attachmentId, Instant.ofEpochSecond(expiresAt.getEpochSecond()));
        return new SignedLink(path, Instant.ofEpochSecond(expiresAt.getEpochSecond()));
    }

    /**
     * Opens an image through a signed preview link.
     *
     * @param attachmentId the attachment
     * @param expires      expiry of the link in epoch seconds
     * @param signature    signature of the link
     * @return the attachment and its content
     */
    Download preview(UUID attachmentId, long expires, String signature) {
        Instant expiresAt = Instant.ofEpochSecond(expires);
        if (!expiresAt.isAfter(clock.instant()) || !signer.verify(attachmentId, expiresAt, signature)) {
            throw new ApexException(HttpStatus.FORBIDDEN, ErrorCode.FORBIDDEN, "The link is invalid or expired.");
        }
        StoredAttachment stored = repository.findById(attachmentId).orElseThrow(AttachmentService::notFound);
        if (!FileNames.PREVIEW_TYPES.contains(stored.attachment().contentType())) {
            throw notFound();
        }
        return open(stored);
    }

    /**
     * Opens the content of an available attachment.
     *
     * @param stored the attachment
     * @return the attachment and its content
     */
    private Download open(StoredAttachment stored) {
        requireAvailable(stored);
        try {
            return new Download(stored.attachment(), blobs.open(stored.storageKey()));
        } catch (IOException e) {
            throw gone();
        }
    }

    /**
     * Fails for files that are deleted, expired or blocked.
     *
     * @param stored the attachment
     */
    private void requireAvailable(StoredAttachment stored) {
        Attachment attachment = stored.attachment();
        if (attachment.status() != AttachmentStatus.READY || !attachment.expiresAt().isAfter(clock.instant())) {
            throw gone();
        }
        if (attachment.verdict() == AttachmentVerdict.BLOCKED) {
            throw new ApexException(HttpStatus.FORBIDDEN, ErrorCode.FILE_TYPE_BLOCKED, "The file was blocked.");
        }
    }

    /**
     * Fails if the disk would drop below the configured free space.
     *
     * @param size size of the new file
     */
    private void requireFreeSpace(long size) {
        try {
            if (blobs.usableSpace() - size < properties.storage().minFree().toBytes()) {
                throw new ApexException(HttpStatus.INSUFFICIENT_STORAGE, ErrorCode.STORAGE_FULL,
                        "The server cannot store files right now.");
            }
        } catch (IOException e) {
            throw new ApexException(HttpStatus.INSUFFICIENT_STORAGE, ErrorCode.STORAGE_FULL,
                    "The server cannot store files right now.");
        }
    }

    /**
     * Deletes the content of a rejected upload. Failures are only logged; such files have no
     * metadata and are not referenced anywhere.
     *
     * @param key storage key
     */
    private void deleteQuietly(String key) {
        try {
            blobs.delete(key);
        } catch (IOException e) {
            LOG.warn("Deleting a rejected upload failed: {}", e.getMessage());
        }
    }

    /**
     * Parses the expected hash.
     *
     * @param hex lowercase or uppercase hex
     * @return the 32 hash bytes
     */
    private static byte[] parseHash(String hex) {
        if (hex == null || !hex.matches("[0-9a-fA-F]{64}")) {
            throw ApexException.invalidRequest("X-Apex-Sha256 must be 64 hex characters.");
        }
        return HexFormat.of().parseHex(hex.toLowerCase(Locale.ROOT));
    }

    /**
     * Creates a SHA-256 digest.
     *
     * @return the digest
     */
    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    /**
     * Creates the error for unknown or invisible attachments.
     *
     * @return the {@code 404} exception
     */
    private static ApexException notFound() {
        return ApexException.notFound("Attachment not found.");
    }

    /**
     * Creates the error for deleted or expired attachments.
     *
     * @return the {@code 410 attachment_gone} exception
     */
    private static ApexException gone() {
        return new ApexException(HttpStatus.GONE, ErrorCode.ATTACHMENT_GONE, "The file expired or was deleted.");
    }

    /**
     * An attachment opened for download.
     *
     * @param attachment metadata
     * @param content    the content; the caller closes it
     */
    record Download(Attachment attachment, InputStream content) {
    }

    /**
     * Counts the bytes read and fails once more than the limit was read.
     */
    private static final class LimitedInputStream extends FilterInputStream {

        /**
         * Maximum number of bytes.
         */
        private final long limit;

        /**
         * Bytes read so far.
         */
        private long count;

        /**
         * Whether the limit was exceeded.
         */
        private boolean exceeded;

        /**
         * Creates the stream.
         *
         * @param in    the wrapped stream
         * @param limit maximum number of bytes
         */
        LimitedInputStream(InputStream in, long limit) {
            super(in);
            this.limit = limit;
        }

        /**
         * Reads one byte.
         *
         * @return the byte, or -1 at the end
         * @throws IOException if reading fails or the limit is exceeded
         */
        @Override
        public int read() throws IOException {
            int value = super.read();
            if (value >= 0) {
                add(1);
            }
            return value;
        }

        /**
         * Reads bytes.
         *
         * @param buffer target buffer
         * @param offset start offset
         * @param length maximum number of bytes
         * @return number of bytes read, or -1 at the end
         * @throws IOException if reading fails or the limit is exceeded
         */
        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            int read = super.read(buffer, offset, length);
            if (read > 0) {
                add(read);
            }
            return read;
        }

        /**
         * Counts bytes and enforces the limit.
         *
         * @param bytes number of bytes read
         * @throws IOException if the limit is exceeded
         */
        private void add(long bytes) throws IOException {
            count += bytes;
            if (count > limit) {
                exceeded = true;
                throw new IOException("Upload exceeds the declared size");
            }
        }

        /**
         * Returns the bytes read so far.
         *
         * @return the count
         */
        long count() {
            return count;
        }

        /**
         * Returns whether the limit was exceeded.
         *
         * @return {@code true} if more than the limit was sent
         */
        boolean exceeded() {
            return exceeded;
        }
    }
}
