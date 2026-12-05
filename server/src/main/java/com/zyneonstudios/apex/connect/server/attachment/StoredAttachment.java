package com.zyneonstudios.apex.connect.server.attachment;

import java.util.UUID;

import com.zyneonstudios.apex.connect.protocol.attachment.Attachment;

/**
 * An attachment with its storage details.
 *
 * @param attachment the public metadata
 * @param messageId  message the file is attached to, or {@code null}
 * @param storageKey key in the blob store
 */
record StoredAttachment(Attachment attachment, UUID messageId, String storageKey) {
}
