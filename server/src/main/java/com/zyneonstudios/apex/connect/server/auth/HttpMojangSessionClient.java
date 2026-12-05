package com.zyneonstudios.apex.connect.server.auth;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.zyneonstudios.apex.connect.protocol.error.ErrorCode;
import com.zyneonstudios.apex.connect.server.config.ApexProperties;
import com.zyneonstudios.apex.connect.server.error.ApexException;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Calls {@code /session/minecraft/hasJoined} of the Mojang session server over HTTPS.
 */
@Component
class HttpMojangSessionClient implements MojangSessionClient {

    /**
     * Logger for unexpected responses.
     */
    private static final Logger LOG = LoggerFactory.getLogger(HttpMojangSessionClient.class);

    /**
     * Suggested delay before retrying when Mojang is unavailable.
     */
    private static final Duration RETRY_AFTER = Duration.ofSeconds(30);

    /**
     * Shape of an undashed UUID as returned by Mojang.
     */
    private static final Pattern UNDASHED_UUID = Pattern.compile("[0-9a-fA-F]{32}");

    /**
     * Relevant part of the {@code hasJoined} response.
     *
     * @param id   undashed Minecraft UUID
     * @param name Minecraft name
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record HasJoinedResponse(String id, String name) {
    }

    /**
     * HTTP client for the session server.
     */
    private final HttpClient httpClient;

    /**
     * JSON mapper for the response.
     */
    private final JsonMapper jsonMapper;

    /**
     * Server configuration.
     */
    private final ApexProperties properties;

    /**
     * Creates the client.
     *
     * @param jsonMapper JSON mapper for the response
     * @param properties server configuration
     */
    HttpMojangSessionClient(JsonMapper jsonMapper, ApexProperties properties) {
        this.jsonMapper = jsonMapper;
        this.properties = properties;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(properties.mojang().timeout())
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Optional<MojangProfile> hasJoined(String username, String serverId) {
        URI uri = URI.create(stripTrailingSlash(properties.mojang().sessionServerUrl().toString())
                + "/session/minecraft/hasJoined?username=" + URLEncoder.encode(username, StandardCharsets.UTF_8)
                + "&serverId=" + URLEncoder.encode(serverId, StandardCharsets.UTF_8));
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(properties.mojang().timeout())
                .header("Accept", "application/json")
                .GET()
                .build();
        HttpResponse<String> response;
        try {
            response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (IOException e) {
            LOG.warn("Mojang session server not reachable: {}", e.toString());
            throw unavailable();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw unavailable();
        }
        if (response.statusCode() == 204 || (response.statusCode() == 200 && response.body().isBlank())) {
            return Optional.empty();
        }
        if (response.statusCode() != 200) {
            LOG.warn("Mojang session server answered with status {}", response.statusCode());
            throw unavailable();
        }
        return parse(response.body());
    }

    /**
     * Parses a successful {@code hasJoined} response.
     *
     * @param body the response body
     * @return the profile, or empty if the body does not contain a valid profile
     */
    Optional<MojangProfile> parse(String body) {
        HasJoinedResponse parsed;
        try {
            parsed = jsonMapper.readValue(body, HasJoinedResponse.class);
        } catch (JacksonException e) {
            LOG.warn("Mojang session server returned an unreadable profile");
            return Optional.empty();
        }
        if (parsed == null || parsed.id() == null || parsed.name() == null
                || !UNDASHED_UUID.matcher(parsed.id()).matches()) {
            return Optional.empty();
        }
        return Optional.of(new MojangProfile(toUuid(parsed.id()), parsed.name()));
    }

    /**
     * Converts an undashed UUID into a {@link UUID}.
     *
     * @param undashed 32 hex characters
     * @return the UUID
     */
    static UUID toUuid(String undashed) {
        return UUID.fromString(undashed.substring(0, 8) + '-' + undashed.substring(8, 12) + '-'
                + undashed.substring(12, 16) + '-' + undashed.substring(16, 20) + '-' + undashed.substring(20));
    }

    /**
     * Removes a trailing slash from a URL.
     *
     * @param url the URL
     * @return the URL without a trailing slash
     */
    private static String stripTrailingSlash(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    /**
     * Creates the exception for an unreachable session server.
     *
     * @return the {@code 503 mojang_unavailable} exception
     */
    private static ApexException unavailable() {
        return new ApexException(HttpStatus.SERVICE_UNAVAILABLE, ErrorCode.MOJANG_UNAVAILABLE,
                "The Mojang session server is not available.", RETRY_AFTER);
    }
}
