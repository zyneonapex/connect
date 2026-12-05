package com.zyneonstudios.apex.connect.server.attachment;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.stereotype.Component;

import com.zyneonstudios.apex.connect.server.config.ApexProperties;

/**
 * Signs and verifies preview links with HMAC-SHA256. Without a configured secret a random key is
 * generated at startup; links then stop working after a restart, which is acceptable for links that
 * live a few minutes.
 */
@Component
class LinkSigner {

    /**
     * HMAC algorithm.
     */
    private static final String ALGORITHM = "HmacSHA256";

    /**
     * The signing key.
     */
    private final SecretKeySpec key;

    /**
     * Creates the signer.
     *
     * @param properties server configuration
     */
    LinkSigner(ApexProperties properties) {
        String secret = properties.attachments().linkSecret();
        byte[] bytes;
        if (secret == null || secret.isBlank()) {
            bytes = new byte[32];
            new SecureRandom().nextBytes(bytes);
        } else {
            bytes = secret.getBytes(StandardCharsets.UTF_8);
        }
        this.key = new SecretKeySpec(bytes, ALGORITHM);
    }

    /**
     * Signs a link.
     *
     * @param attachmentId the attachment
     * @param expiresAt    expiry of the link
     * @return the signature, base64url without padding
     */
    String sign(UUID attachmentId, Instant expiresAt) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(key);
            byte[] signature = mac.doFinal((attachmentId + ":" + expiresAt.getEpochSecond())
                    .getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(signature);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA256 is not available", e);
        }
    }

    /**
     * Verifies a signature in constant time.
     *
     * @param attachmentId the attachment
     * @param expiresAt    expiry of the link
     * @param signature    the presented signature
     * @return {@code true} if the signature matches
     */
    boolean verify(UUID attachmentId, Instant expiresAt, String signature) {
        if (signature == null) {
            return false;
        }
        return MessageDigest.isEqual(sign(attachmentId, expiresAt).getBytes(StandardCharsets.US_ASCII),
                signature.getBytes(StandardCharsets.US_ASCII));
    }
}
