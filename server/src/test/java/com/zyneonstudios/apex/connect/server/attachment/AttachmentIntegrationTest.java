package com.zyneonstudios.apex.connect.server.attachment;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.zyneonstudios.apex.connect.protocol.attachment.Attachment;
import com.zyneonstudios.apex.connect.protocol.attachment.AttachmentStatus;
import com.zyneonstudios.apex.connect.protocol.attachment.SignedLink;
import com.zyneonstudios.apex.connect.protocol.chat.Conversation;
import com.zyneonstudios.apex.connect.protocol.chat.Message;
import com.zyneonstudios.apex.connect.protocol.chat.MessageCreate;
import com.zyneonstudios.apex.connect.protocol.chat.MessagePage;
import com.zyneonstudios.apex.connect.protocol.user.UserRole;
import com.zyneonstudios.apex.connect.server.IntegrationTestSupport;

/**
 * End-to-end tests of attachments.
 */
class AttachmentIntegrationTest extends IntegrationTestSupport {

    /**
     * Deletes expired files.
     */
    @Autowired
    private AttachmentFiles files;

    /**
     * HTTP client for raw uploads and downloads.
     */
    private final HttpClient http = HttpClient.newHttpClient();

    /**
     * Creates the test.
     */
    AttachmentIntegrationTest() {
    }

    /**
     * Uploads raw bytes.
     *
     * @param user           the uploader
     * @param conversationId the conversation
     * @param name           file name
     * @param content        content
     * @param hash           declared SHA-256 hex
     * @return the response
     */
    private HttpResponse<String> upload(TestUser user, UUID conversationId, String name, byte[] content, String hash) {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/v1/conversations/"
                        + conversationId + "/attachments"))
                .header("Authorization", "Bearer " + user.accessToken())
                .header("Content-Type", "application/octet-stream")
                .header("X-Apex-File-Name", URLEncoder.encode(name, StandardCharsets.UTF_8).replace("+", "%20"))
                .header("X-Apex-Sha256", hash)
                .POST(HttpRequest.BodyPublishers.ofByteArray(content))
                .build();
        return send(request, HttpResponse.BodyHandlers.ofString());
    }

    /**
     * Downloads raw bytes.
     *
     * @param path        request path
     * @param accessToken access token, or {@code null}
     * @return the response
     */
    private HttpResponse<byte[]> download(String path, String accessToken) {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET();
        if (accessToken != null) {
            request.header("Authorization", "Bearer " + accessToken);
        }
        return send(request.build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    /**
     * Sends a request.
     *
     * @param request the request
     * @param handler body handler
     * @param <T>     body type
     * @return the response
     */
    private <T> HttpResponse<T> send(HttpRequest request, HttpResponse.BodyHandler<T> handler) {
        try {
            return http.send(request, handler);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    /**
     * Computes a SHA-256 in hex.
     *
     * @param content the content
     * @return lowercase hex
     */
    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Creates two friends and their conversation.
     *
     * @param alice one user
     * @param bob   the other user
     * @return id of the conversation
     */
    private UUID conversation(TestUser alice, TestUser bob) {
        befriend(alice, bob);
        return body(post("/v1/conversations/direct", Map.of("userId", bob.id()), alice.accessToken()),
                Conversation.class).id();
    }

    /**
     * A file is uploaded, sent with a message, downloaded with safe headers and previewed through
     * a signed link; deleting the message deletes the file.
     */
    @Test
    void uploadSendDownload() {
        TestUser alice = newUser(UserRole.USER);
        TestUser bob = newUser(UserRole.USER);
        UUID conversationId = conversation(alice, bob);
        byte[] content = "not really a png".getBytes(StandardCharsets.UTF_8);

        HttpResponse<String> uploaded = upload(alice, conversationId, "../Screen shot ä.png", content, sha256(content));
        assertEquals(201, uploaded.statusCode(), uploaded.body());
        Attachment attachment = json.readValue(uploaded.body(), Attachment.class);
        assertEquals("_Screen shot ä.png", attachment.fileName());
        assertEquals("image/png", attachment.contentType());
        assertEquals(AttachmentStatus.READY, attachment.status());

        Message message = body(post("/v1/conversations/" + conversationId + "/messages",
                new MessageCreate(UUID.randomUUID(), null, null, List.of(attachment.id())), alice.accessToken()),
                Message.class);
        assertEquals(1, message.attachments().size());
        assertProblem(post("/v1/conversations/" + conversationId + "/messages",
                new MessageCreate(UUID.randomUUID(), "again", null, List.of(attachment.id())), alice.accessToken()),
                400, "invalid_request");

        MessagePage page = body(get("/v1/conversations/" + conversationId + "/messages", bob.accessToken()),
                MessagePage.class);
        assertEquals(attachment.id(), page.messages().getFirst().attachments().getFirst().id());

        HttpResponse<byte[]> downloaded = download("/v1/attachments/" + attachment.id(), bob.accessToken());
        assertEquals(200, downloaded.statusCode());
        assertArrayEquals(content, downloaded.body());
        assertTrue(downloaded.headers().firstValue("Content-Disposition").orElseThrow().startsWith("attachment"));
        assertEquals("sandbox", downloaded.headers().firstValue("Content-Security-Policy").orElseThrow());
        assertEquals("nosniff", downloaded.headers().firstValue("X-Content-Type-Options").orElseThrow());

        TestUser eve = newUser(UserRole.USER);
        assertEquals(404, download("/v1/attachments/" + attachment.id(), eve.accessToken()).statusCode());

        SignedLink link = body(post("/v1/attachments/" + attachment.id() + "/link", null, bob.accessToken()),
                SignedLink.class);
        assertArrayEquals(content, download(link.path(), null).body());
        assertEquals(403, download(link.path().replace("sig=", "sig=x"), null).statusCode());

        assertEquals(204, delete("/v1/messages/" + message.id(), alice.accessToken()).statusCode());
        assertEquals(410, download("/v1/attachments/" + attachment.id(), bob.accessToken()).statusCode());
    }

    /**
     * Wrong hashes, blocked types and strangers are rejected; expired files are gone.
     */
    @Test
    void rejectionsAndExpiry() {
        TestUser alice = newUser(UserRole.USER);
        TestUser bob = newUser(UserRole.USER);
        TestUser eve = newUser(UserRole.USER);
        UUID conversationId = conversation(alice, bob);
        byte[] content = "content".getBytes(StandardCharsets.UTF_8);

        assertProblem(upload(alice, conversationId, "a.txt", content, sha256("other".getBytes(StandardCharsets.UTF_8))),
                400, "invalid_request");
        assertProblem(upload(alice, conversationId, "setup.exe", content, sha256(content)), 422, "file_type_blocked");
        assertProblem(upload(alice, conversationId, "a.txt", content, "nothex"), 400, "invalid_request");
        assertProblem(upload(eve, conversationId, "a.txt", content, sha256(content)), 404, "not_found");

        Attachment attachment = json.readValue(upload(bob, conversationId, "notes.txt", content, sha256(content))
                .body(), Attachment.class);
        assertProblem(post("/v1/attachments/" + attachment.id() + "/link", null, alice.accessToken()),
                400, "invalid_request");
        jdbc.sql("UPDATE attachments SET expires_at = now() - interval '1 minute' WHERE id = :id")
                .param("id", attachment.id())
                .update();
        files.deleteExpired();
        assertEquals("deleted", jdbc.sql("SELECT status FROM attachments WHERE id = :id")
                .param("id", attachment.id()).query(String.class).single());
        assertEquals(410, download("/v1/attachments/" + attachment.id(), alice.accessToken()).statusCode());
    }
}
