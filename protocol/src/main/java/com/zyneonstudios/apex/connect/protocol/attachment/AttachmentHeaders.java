package com.zyneonstudios.apex.connect.protocol.attachment;

/**
 * Request headers and limits of the attachment upload
 * ({@code POST /v1/conversations/{id}/attachments}).
 * <p>
 * The body is the raw file content. {@code Content-Length} is required; the file name and the
 * hash are sent in headers so they never appear in URLs or access logs.
 */
public final class AttachmentHeaders {

    /**
     * File name, UTF-8 and percent-encoded (RFC 3986), at most 255 characters after decoding.
     */
    public static final String FILE_NAME = "X-Apex-File-Name";

    /**
     * SHA-256 of the content, lowercase hex. The upload is rejected if the content does not match.
     */
    public static final String SHA256 = "X-Apex-Sha256";

    /**
     * Maximum number of attachments per message.
     */
    public static final int MAX_PER_MESSAGE = 10;

    /**
     * Prevents instantiation of this constants class.
     */
    private AttachmentHeaders() {
    }
}
