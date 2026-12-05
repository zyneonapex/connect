package com.zyneonstudios.apex.connect.server.attachment;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.core.io.InputStreamResource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.zyneonstudios.apex.connect.protocol.attachment.Attachment;
import com.zyneonstudios.apex.connect.protocol.attachment.AttachmentHeaders;
import com.zyneonstudios.apex.connect.protocol.attachment.SignedLink;
import com.zyneonstudios.apex.connect.server.auth.ApexPrincipal;
import com.zyneonstudios.apex.connect.server.error.ApexException;

/**
 * Endpoints for uploading and downloading attachments.
 */
@RestController
class AttachmentController {

    /**
     * Uploads, downloads and preview links.
     */
    private final AttachmentService attachments;

    /**
     * Creates the controller.
     *
     * @param attachments uploads, downloads and preview links
     */
    AttachmentController(AttachmentService attachments) {
        this.attachments = attachments;
    }

    /**
     * Uploads a file. The body is the raw content; name and hash come in headers.
     *
     * @param actor          the uploader
     * @param conversationId the conversation
     * @param fileName       percent-encoded file name
     * @param sha256         expected SHA-256, hex
     * @param request        the request, for the body stream
     * @return the stored attachment
     */
    @PostMapping("/v1/conversations/{conversationId}/attachments")
    @ResponseStatus(HttpStatus.CREATED)
    Attachment upload(@AuthenticationPrincipal ApexPrincipal actor, @PathVariable UUID conversationId,
                      @RequestHeader(name = AttachmentHeaders.FILE_NAME, required = false) String fileName,
                      @RequestHeader(name = AttachmentHeaders.SHA256, required = false) String sha256,
                      HttpServletRequest request) {
        try {
            return attachments.upload(actor, conversationId, fileName, sha256, request.getContentLengthLong(),
                    request.getInputStream());
        } catch (IOException e) {
            throw ApexException.invalidRequest("The upload could not be read.");
        }
    }

    /**
     * Downloads an attachment.
     *
     * @param actor        a member of the conversation
     * @param attachmentId the attachment
     * @return the content with download-only headers
     */
    @GetMapping("/v1/attachments/{attachmentId}")
    ResponseEntity<InputStreamResource> download(@AuthenticationPrincipal ApexPrincipal actor,
                                                 @PathVariable UUID attachmentId) {
        return respond(attachments.download(actor, attachmentId));
    }

    /**
     * Creates a short-lived preview link for an image.
     *
     * @param actor        a member of the conversation
     * @param attachmentId the attachment
     * @return the signed link
     */
    @PostMapping("/v1/attachments/{attachmentId}/link")
    SignedLink link(@AuthenticationPrincipal ApexPrincipal actor, @PathVariable UUID attachmentId) {
        return attachments.link(actor, attachmentId);
    }

    /**
     * Loads an image through a signed preview link, without an access token.
     *
     * @param attachmentId the attachment
     * @param expires      expiry of the link in epoch seconds
     * @param sig          signature of the link
     * @return the content
     */
    @GetMapping("/v1/attachments/{attachmentId}/preview")
    ResponseEntity<InputStreamResource> preview(@PathVariable UUID attachmentId, @RequestParam long expires,
                                                @RequestParam String sig) {
        return respond(attachments.preview(attachmentId, expires, sig));
    }

    /**
     * Builds a download response: always as attachment, never sniffed, sandboxed.
     *
     * @param download the opened attachment
     * @return the response
     */
    private static ResponseEntity<InputStreamResource> respond(AttachmentService.Download download) {
        Attachment attachment = download.attachment();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(attachment.contentType()))
                .contentLength(attachment.size())
                .cacheControl(CacheControl.noStore().cachePrivate())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(attachment.fileName(), StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Security-Policy", "sandbox")
                .body(new InputStreamResource(download.content()));
    }
}
