package com.zyneonstudios.apex.connect.server.attachment;

import java.util.UUID;

import org.springframework.stereotype.Component;

import com.zyneonstudios.apex.connect.server.user.PersonalData;

/**
 * Uploaded files in the data export (metadata only). Before an account is deleted, all its files
 * are deleted from storage.
 */
@Component
class AttachmentData implements PersonalData {

    /**
     * Database access for attachments.
     */
    private final AttachmentRepository repository;

    /**
     * Deletes stored files.
     */
    private final AttachmentFiles files;

    /**
     * Creates the component.
     *
     * @param repository database access for attachments
     * @param files      deletes stored files
     */
    AttachmentData(AttachmentRepository repository, AttachmentFiles files) {
        this.repository = repository;
        this.files = files;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String exportFileName() {
        return "attachments.json";
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Object export(UUID userId) {
        return repository.byUploader(userId);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void beforeAccountDeletion(UUID userId) {
        files.deleteForUploader(userId);
    }
}
