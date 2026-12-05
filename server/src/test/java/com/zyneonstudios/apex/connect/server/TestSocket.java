package com.zyneonstudios.apex.connect.server;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.fail;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import tools.jackson.databind.json.JsonMapper;

/**
 * Minimal WebSocket client for integration tests: collects received frames and the close code.
 */
public final class TestSocket implements WebSocket.Listener, AutoCloseable {

    /**
     * Default time to wait for an expected frame.
     */
    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    /**
     * Received frames, parsed as JSON objects.
     */
    private final BlockingQueue<Map<?, ?>> frames = new LinkedBlockingQueue<>();

    /**
     * Completed with the close code when the server closes the connection.
     */
    private final CompletableFuture<Integer> closed = new CompletableFuture<>();

    /**
     * JSON mapper for parsing frames.
     */
    private final JsonMapper json;

    /**
     * Collects fragments of a text frame.
     */
    private final StringBuilder partial = new StringBuilder();

    /**
     * The open WebSocket.
     */
    private WebSocket socket;

    /**
     * Creates the client.
     *
     * @param json JSON mapper for parsing frames
     */
    private TestSocket(JsonMapper json) {
        this.json = json;
    }

    /**
     * Connects to the server.
     *
     * @param port        server port
     * @param accessToken access token for the handshake
     * @param json        JSON mapper
     * @return the connected client
     */
    public static TestSocket connect(int port, String accessToken, JsonMapper json) {
        TestSocket client = new TestSocket(json);
        client.socket = HttpClient.newHttpClient().newWebSocketBuilder()
                .header("Authorization", "Bearer " + accessToken)
                .buildAsync(URI.create("ws://localhost:" + port + "/v1/ws"), client)
                .orTimeout(10, TimeUnit.SECONDS)
                .join();
        return client;
    }

    /**
     * Sends a client operation.
     *
     * @param type operation type
     * @param ref  correlation id, or {@code null}
     * @param data operation data
     */
    public void send(String type, String ref, Object data) {
        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("v", 1);
        envelope.put("type", type);
        envelope.put("ref", ref);
        envelope.put("data", data);
        socket.sendText(json.writeValueAsString(envelope), true).join();
    }

    /**
     * Waits for the next frame of a type and skips all other frames.
     *
     * @param type expected type
     * @return the frame
     */
    public Map<?, ?> await(String type) {
        long deadline = System.nanoTime() + TIMEOUT.toNanos();
        List<String> skipped = new ArrayList<>();
        while (System.nanoTime() < deadline) {
            try {
                Map<?, ?> frame = frames.poll(100, TimeUnit.MILLISECONDS);
                if (frame != null) {
                    if (type.equals(frame.get("type"))) {
                        return frame;
                    }
                    skipped.add(String.valueOf(frame.get("type")));
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
        }
        return fail("No " + type + " frame received; skipped " + skipped);
    }

    /**
     * Returns the data of the next frame of a type.
     *
     * @param type expected type
     * @return the data object
     */
    public Map<?, ?> awaitData(String type) {
        Map<?, ?> data = (Map<?, ?>) await(type).get("data");
        assertNotNull(data);
        return data;
    }

    /**
     * Asserts that no frame of a type arrives within a short time.
     *
     * @param type the type
     * @param wait how long to wait
     */
    public void assertNone(String type, Duration wait) {
        long deadline = System.nanoTime() + wait.toNanos();
        while (System.nanoTime() < deadline) {
            try {
                Map<?, ?> frame = frames.poll(50, TimeUnit.MILLISECONDS);
                if (frame != null && type.equals(frame.get("type"))) {
                    fail("Unexpected " + type + " frame: " + frame);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
        }
    }

    /**
     * Waits until the server closes the connection.
     *
     * @return the close code
     */
    public int awaitClose() {
        return closed.orTimeout(TIMEOUT.toSeconds(), TimeUnit.SECONDS).join();
    }

    /**
     * Collects text frames.
     *
     * @param webSocket the socket
     * @param data      a fragment
     * @param last      whether the frame is complete
     * @return a stage completed when the next frame may be delivered
     */
    @Override
    public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
        partial.append(data);
        if (last) {
            frames.add(json.readValue(partial.toString(), Map.class));
            partial.setLength(0);
        }
        webSocket.request(1);
        return null;
    }

    /**
     * Records the close code.
     *
     * @param webSocket  the socket
     * @param statusCode close code
     * @param reason     close reason
     * @return {@code null}
     */
    @Override
    public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
        closed.complete(statusCode);
        return null;
    }

    /**
     * Records errors as abnormal closes.
     *
     * @param webSocket the socket
     * @param error     the error
     */
    @Override
    public void onError(WebSocket webSocket, Throwable error) {
        closed.complete(1006);
    }

    /**
     * Closes the connection if it is still open.
     */
    @Override
    public void close() {
        if (!socket.isOutputClosed()) {
            socket.sendClose(WebSocket.NORMAL_CLOSURE, "").exceptionally(e -> null);
        }
        socket.abort();
    }
}
