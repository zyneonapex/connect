package com.zyneonstudios.apex.connect.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.zyneonstudios.apex.connect.protocol.auth.ChallengeRequest;
import com.zyneonstudios.apex.connect.protocol.auth.ChallengeResponse;
import com.zyneonstudios.apex.connect.protocol.auth.RefreshRequest;
import com.zyneonstudios.apex.connect.protocol.auth.TokenResponse;
import com.zyneonstudios.apex.connect.protocol.auth.VerifyRequest;
import com.zyneonstudios.apex.connect.protocol.user.UserRole;
import com.zyneonstudios.apex.connect.server.auth.MojangProfile;
import com.zyneonstudios.apex.connect.server.auth.MojangSessionClient;
import com.zyneonstudios.apex.connect.server.ratelimit.RateLimiter;

import tools.jackson.databind.json.JsonMapper;

/**
 * Base class for end-to-end tests against a running server and a PostgreSQL container.
 * <p>
 * The Mojang session server and the rate limiter are mocked; all subclasses share one Spring
 * context and one database. Tests create their own users with random ids, so they do not
 * interfere with each other. Skipped when Docker is not available.
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"apex.storage.root=build/test-files", "apex.storage.min-free=0B"})
@Import(TestcontainersConfiguration.class)
public abstract class IntegrationTestSupport {

    /**
     * A user created for a test.
     *
     * @param id     Minecraft UUID
     * @param name   Minecraft name
     * @param tokens tokens of the user's session
     */
    public record TestUser(UUID id, String name, TokenResponse tokens) {

        /**
         * Returns the access token of the user's session.
         *
         * @return the access token
         */
        public String accessToken() {
            return tokens.accessToken();
        }
    }

    /**
     * Mocked Mojang session server.
     */
    @MockitoBean
    protected MojangSessionClient mojang;

    /**
     * Mocked rate limiter that allows everything; rate limits are covered by unit tests.
     */
    @MockitoBean
    protected RateLimiter rateLimiter;

    /**
     * JDBC client for preparing test data.
     */
    @Autowired
    protected JdbcClient jdbc;

    /**
     * JSON mapper of the application.
     */
    @Autowired
    protected JsonMapper json;

    /**
     * Port of the running server.
     */
    @Value("${local.server.port}")
    protected int port;

    /**
     * HTTP client for requests to the server.
     */
    private final HttpClient http = HttpClient.newHttpClient();

    /**
     * Creates the test support.
     */
    protected IntegrationTestSupport() {
    }

    /**
     * Creates an account that Mojang will confirm, without signing it in.
     *
     * @param allowlisted whether to put the account on the allowlist
     * @return id and name of the account, without tokens
     */
    protected TestUser newAccount(boolean allowlisted) {
        UUID id = UUID.randomUUID();
        String name = "u" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        when(mojang.hasJoined(eq(name), anyString())).thenReturn(Optional.of(new MojangProfile(id, name)));
        if (allowlisted) {
            jdbc.sql("INSERT INTO access_allowlist (user_id, note) VALUES (:id, 'test')").param("id", id).update();
        }
        return new TestUser(id, name, null);
    }

    /**
     * Creates an allowlisted account with a role and signs it in.
     *
     * @param role the role
     * @return the signed-in user
     */
    protected TestUser newUser(UserRole role) {
        TestUser account = newAccount(true);
        TokenResponse tokens = login(account.name());
        if (role != UserRole.USER) {
            jdbc.sql("UPDATE users SET role = :role WHERE id = :id")
                    .param("role", role.code())
                    .param("id", account.id())
                    .update();
            tokens = refresh(tokens.refreshToken());
        }
        return new TestUser(account.id(), account.name(), tokens);
    }

    /**
     * Signs in and expects success.
     *
     * @param name Minecraft name of an account created with {@link #newAccount}
     * @return the tokens
     */
    protected TokenResponse login(String name) {
        HttpResponse<String> response = tryLogin(name);
        assertEquals(200, response.statusCode(), response.body());
        return json.readValue(response.body(), TokenResponse.class);
    }

    /**
     * Requests a challenge and tries to verify it.
     *
     * @param name Minecraft name
     * @return the verify response
     */
    protected HttpResponse<String> tryLogin(String name) {
        return post("/v1/auth/verify", new VerifyRequest(challenge().challengeId(), name, "Test device"), null);
    }

    /**
     * Requests a login challenge.
     *
     * @return the challenge
     */
    protected ChallengeResponse challenge() {
        HttpResponse<String> response = post("/v1/auth/challenge", new ChallengeRequest("nex-app"), null);
        assertEquals(200, response.statusCode(), response.body());
        return json.readValue(response.body(), ChallengeResponse.class);
    }

    /**
     * Refreshes and expects success.
     *
     * @param refreshToken the refresh token
     * @return the new tokens
     */
    protected TokenResponse refresh(String refreshToken) {
        HttpResponse<String> response = post("/v1/auth/refresh", new RefreshRequest(refreshToken), null);
        assertEquals(200, response.statusCode(), response.body());
        return json.readValue(response.body(), TokenResponse.class);
    }

    /**
     * Opens a WebSocket connection and waits for {@code hello}.
     *
     * @param user the user
     * @return the connected client
     */
    protected TestSocket connect(TestUser user) {
        TestSocket socket = TestSocket.connect(port, user.accessToken(), json);
        socket.await("hello");
        return socket;
    }

    /**
     * Makes two users friends through the API.
     *
     * @param a one user
     * @param b the other user
     */
    protected void befriend(TestUser a, TestUser b) {
        assertEquals(200, post("/v1/friends/requests", Map.of("userId", b.id()), a.accessToken()).statusCode());
        assertEquals(200, post("/v1/friends/requests/" + a.id() + "/accept", null, b.accessToken()).statusCode());
    }

    /**
     * Sends a JSON PATCH request.
     *
     * @param path        request path
     * @param body        request body, may be {@code null}
     * @param accessToken access token, or {@code null}
     * @return the response
     */
    protected HttpResponse<String> patch(String path, Object body, String accessToken) {
        return send("PATCH", path, body, accessToken);
    }

    /**
     * Sends a JSON POST request.
     *
     * @param path        request path
     * @param body        request body, may be {@code null}
     * @param accessToken access token, or {@code null}
     * @return the response
     */
    protected HttpResponse<String> post(String path, Object body, String accessToken) {
        return send("POST", path, body, accessToken);
    }

    /**
     * Sends a JSON PUT request.
     *
     * @param path        request path
     * @param body        request body, may be {@code null}
     * @param accessToken access token, or {@code null}
     * @return the response
     */
    protected HttpResponse<String> put(String path, Object body, String accessToken) {
        return send("PUT", path, body, accessToken);
    }

    /**
     * Sends a GET request.
     *
     * @param path        request path
     * @param accessToken access token, or {@code null}
     * @return the response
     */
    protected HttpResponse<String> get(String path, String accessToken) {
        return send("GET", path, null, accessToken);
    }

    /**
     * Sends a DELETE request.
     *
     * @param path        request path
     * @param accessToken access token, or {@code null}
     * @return the response
     */
    protected HttpResponse<String> delete(String path, String accessToken) {
        return send("DELETE", path, null, accessToken);
    }

    /**
     * Parses a JSON response body.
     *
     * @param response the response, expected to have status 200 or 201
     * @param type     target type
     * @param <T>      target type
     * @return the parsed body
     */
    protected <T> T body(HttpResponse<String> response, Class<T> type) {
        assertEquals(2, response.statusCode() / 100, response.body());
        return json.readValue(response.body(), type);
    }

    /**
     * Asserts that a response is a problem with the given status and error code.
     *
     * @param response the response
     * @param status   expected HTTP status
     * @param code     expected error code
     * @return the problem document
     */
    protected Map<?, ?> assertProblem(HttpResponse<String> response, int status, String code) {
        assertEquals(status, response.statusCode(), response.body());
        Map<?, ?> problem = json.readValue(response.body(), Map.class);
        assertEquals(code, problem.get("code"));
        return problem;
    }

    /**
     * Sends a request.
     *
     * @param method      HTTP method
     * @param path        request path
     * @param body        JSON body, may be {@code null}
     * @param accessToken access token, or {@code null}
     * @return the response
     */
    private HttpResponse<String> send(String method, String path, Object body, String accessToken) {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .method(method, body == null
                        ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
        if (body != null) {
            request.header("Content-Type", "application/json");
        }
        if (accessToken != null) {
            request.header("Authorization", "Bearer " + accessToken);
        }
        try {
            return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new IllegalStateException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
