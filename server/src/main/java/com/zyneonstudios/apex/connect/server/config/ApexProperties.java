package com.zyneonstudios.apex.connect.server.config;

import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.unit.DataSize;

import com.zyneonstudios.apex.connect.protocol.access.AccessMode;

/**
 * Typed configuration under the prefix {@code apex}.
 * <p>
 * Secrets are only set through environment variables and are masked by {@code toString()} of the
 * records that hold them.
 *
 * @param storage     storage of files on the server
 * @param attachments limits and retention of attachments
 * @param auth        login challenges, tokens and allowed clients
 * @param mojang      access to the Mojang session server
 * @param access      access mode defaults
 * @param rtc         STUN/TURN configuration for P2P transfers
 */
@ConfigurationProperties("apex")
public record ApexProperties(
        @DefaultValue Storage storage,
        @DefaultValue Attachments attachments,
        @DefaultValue Auth auth,
        @DefaultValue Mojang mojang,
        @DefaultValue Access access,
        @DefaultValue Rtc rtc) {

    /**
     * Storage of files on the server.
     *
     * @param root    root directory for attachments and temporary uploads
     * @param minFree free disk space below which new uploads are rejected
     */
    public record Storage(
            @DefaultValue("./data/files") Path root,
            @DefaultValue("5GB") DataSize minFree) {
    }

    /**
     * Limits and retention of attachments.
     *
     * @param retention  how long a file is kept before it is deleted
     * @param maxSize    maximum size of a single file
     * @param userQuota  maximum total size of a user's active attachments
     * @param linkTtl    validity of signed preview links
     * @param linkSecret key for signing preview links; a random key is used when unset
     */
    public record Attachments(
            @DefaultValue("14d") Duration retention,
            @DefaultValue("25MB") DataSize maxSize,
            @DefaultValue("500MB") DataSize userQuota,
            @DefaultValue("5m") Duration linkTtl,
            String linkSecret) {

        /**
         * Returns a representation without the link secret.
         *
         * @return representation with the secret masked
         */
        @Override
        public String toString() {
            return "Attachments[retention=" + retention
                    + ", maxSize=" + maxSize
                    + ", userQuota=" + userQuota
                    + ", linkTtl=" + linkTtl
                    + ", linkSecret=" + (linkSecret == null || linkSecret.isBlank() ? "<unset>" : "***") + "]";
        }
    }

    /**
     * Login challenges, tokens and allowed clients.
     *
     * @param challengeTtl    validity of a login challenge
     * @param accessTokenTtl  validity of an access token
     * @param refreshTokenTtl sliding validity of a refresh token
     * @param allowedClients  client ids that may sign in
     */
    public record Auth(
            @DefaultValue("2m") Duration challengeTtl,
            @DefaultValue("1h") Duration accessTokenTtl,
            @DefaultValue("60d") Duration refreshTokenTtl,
            @DefaultValue("nex-app") List<String> allowedClients) {
    }

    /**
     * Access to the Mojang session server.
     *
     * @param sessionServerUrl base URL of the session server
     * @param timeout          connect and request timeout
     */
    public record Mojang(
            @DefaultValue("https://sessionserver.mojang.com") URI sessionServerUrl,
            @DefaultValue("5s") Duration timeout) {
    }

    /**
     * Access mode defaults.
     *
     * @param defaultMode access mode used until an admin sets one at runtime
     */
    public record Access(@DefaultValue("allowlist") AccessMode defaultMode) {
    }

    /**
     * STUN/TURN configuration for P2P transfers.
     *
     * @param stunUrls      STUN servers handed out to clients
     * @param turnUrls      TURN servers handed out to clients
     * @param turnSecret    secret shared with coturn ({@code use-auth-secret})
     * @param credentialTtl validity of generated TURN credentials
     */
    public record Rtc(
            @DefaultValue List<String> stunUrls,
            @DefaultValue List<String> turnUrls,
            String turnSecret,
            @DefaultValue("10m") Duration credentialTtl) {

        /**
         * Returns a representation without the TURN secret.
         *
         * @return representation with the secret masked
         */
        @Override
        public String toString() {
            return "Rtc[stunUrls=" + stunUrls
                    + ", turnUrls=" + turnUrls
                    + ", turnSecret=" + (turnSecret == null || turnSecret.isBlank() ? "<unset>" : "***")
                    + ", credentialTtl=" + credentialTtl + "]";
        }
    }
}
