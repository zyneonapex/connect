package com.zyneonstudios.apex.connect.server.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpServer;
import com.zyneonstudios.apex.connect.protocol.error.ErrorCode;
import com.zyneonstudios.apex.connect.server.TestProperties;
import com.zyneonstudios.apex.connect.server.error.ApexException;

import tools.jackson.databind.json.JsonMapper;

/**
 * Tests for {@link HttpMojangSessionClient} against a local fake session server.
 */
class HttpMojangSessionClientTest {

    /**
     * Fake session server.
     */
    private HttpServer server;

    /**
     * Status code the fake server answers with.
     */
    private final AtomicReference<Integer> status = new AtomicReference<>(200);

    /**
     * Body the fake server answers with.
     */
    private final AtomicReference<String> body = new AtomicReference<>("");

    /**
     * Raw query of the last request.
     */
    private final AtomicReference<String> lastQuery = new AtomicReference<>();

    /**
     * Client under test.
     */
    private HttpMojangSessionClient client;

    /**
     * Creates the test.
     */
    HttpMojangSessionClientTest() {
    }

    /**
     * Starts the fake session server.
     *
     * @throws IOException if the server cannot be started
     */
    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/session/minecraft/hasJoined", exchange -> {
            lastQuery.set(exchange.getRequestURI().getRawQuery());
            byte[] bytes = body.get().getBytes(StandardCharsets.UTF_8);
            int code = status.get();
            exchange.sendResponseHeaders(code, code == 204 ? -1 : bytes.length);
            if (code != 204) {
                try (OutputStream out = exchange.getResponseBody()) {
                    out.write(bytes);
                }
            }
            exchange.close();
        });
        server.start();
        URI url = URI.create("http://127.0.0.1:" + server.getAddress().getPort());
        client = new HttpMojangSessionClient(JsonMapper.builder().build(), TestProperties.withMojangUrl(url));
    }

    /**
     * Stops the fake session server.
     */
    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    /**
     * A confirmed join returns the profile with a dashed UUID.
     */
    @Test
    void confirmedJoinReturnsProfile() {
        body.set("""
                {"id":"069a79f444e94726a5befca90e38aaf5","name":"Notch","properties":[{"name":"textures","value":"x"}]}
                """);
        MojangProfile profile = client.hasJoined("notch", "abc123").orElseThrow();
        assertEquals(UUID.fromString("069a79f4-44e9-4726-a5be-fca90e38aaf5"), profile.id());
        assertEquals("Notch", profile.name());
        assertEquals("username=notch&serverId=abc123", lastQuery.get());
    }

    /**
     * An unconfirmed join returns an empty result.
     */
    @Test
    void unconfirmedJoinReturnsEmpty() {
        status.set(204);
        assertTrue(client.hasJoined("notch", "abc123").isEmpty());
    }

    /**
     * A malformed profile is treated as unconfirmed.
     */
    @Test
    void malformedProfileReturnsEmpty() {
        body.set("{\"id\":\"not-a-uuid\",\"name\":\"Notch\"}");
        assertTrue(client.hasJoined("notch", "abc123").isEmpty());
    }

    /**
     * Server errors are reported as {@code mojang_unavailable}.
     */
    @Test
    void serverErrorIsUnavailable() {
        status.set(503);
        ApexException exception = assertThrows(ApexException.class, () -> client.hasJoined("notch", "abc123"));
        assertEquals(ErrorCode.MOJANG_UNAVAILABLE, exception.code());
    }
}
