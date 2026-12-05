package com.zyneonstudios.apex.connect.server.attachment;

import java.io.IOException;
import java.time.Clock;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Deletes stored files: after expiry, with their message and with their uploader's account. The
 * metadata stays with status {@code deleted}, so clients can show "file expired".
 */
@Component
public class AttachmentFiles {

    /**
     * Logger of this class.
     */
    private static final Logger LOG = LoggerFactory.getLogger(AttachmentFiles.class);

    /**
     * Number of expired files handled per batch.
     */
    private static final int BATCH_SIZE = 500;

    /**
     * Maximum number of batches per run, so files that cannot be deleted do not keep a run busy.
     */
    private static final int MAX_BATCHES = 20;

    /**
     * Database access for attachments.
     */
    private final AttachmentRepository repository;

    /**
     * File storage.
     */
    private final BlobStore blobs;

    /**
     * Application clock.
     */
    private final Clock clock;

    /**
     * Creates the component.
     *
     * @param repository database access for attachments
     * @param blobs      file storage
     * @param clock      application clock
     */
    AttachmentFiles(AttachmentRepository repository, BlobStore blobs, Clock clock) {
        this.repository = repository;
        this.blobs = blobs;
        this.clock = clock;
    }

    /**
     * Deletes expired files, every hour.
     */
    @Scheduled(cron = "0 7 * * * *", zone = "UTC")
    void deleteExpired() {
        int deleted = 0;
        for (int round = 0; round < MAX_BATCHES; round++) {
            List<StoredAttachment> batch = repository.expired(clock.instant(), BATCH_SIZE);
            batch.forEach(this::delete);
            deleted += batch.size();
            if (batch.size() < BATCH_SIZE) {
                break;
            }
        }
        if (deleted > 0) {
            LOG.info("Deleted {} expired attachments", deleted);
        }
    }

    /**
     * Deletes the files of a message, after the message was deleted.
     *
     * @param messageId the message
     */
    public void deleteForMessage(UUID messageId) {
        repository.storedByMessage(messageId).forEach(this::delete);
    }

    /**
     * Deletes all files a user uploaded, before the account is deleted.
     *
     * @param uploaderId the user
     */
    public void deleteForUploader(UUID uploaderId) {
        repository.storedByUploader(uploaderId).forEach(this::delete);
    }

    /**
     * Deletes one file and marks it deleted. If the file cannot be removed, the metadata stays and
     * the next run tries again.
     *
     * @param attachment the file
     */
    private void delete(StoredAttachment attachment) {
        try {
            blobs.delete(attachment.storageKey());
            repository.markDeleted(attachment.attachment().id());
        } catch (IOException e) {
            LOG.warn("Deleting attachment {} failed: {}", attachment.attachment().id(), e.getMessage());
        }
    }
}
