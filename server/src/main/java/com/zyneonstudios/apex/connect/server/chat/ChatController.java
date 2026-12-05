package com.zyneonstudios.apex.connect.server.chat;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.zyneonstudios.apex.connect.protocol.chat.Conversation;
import com.zyneonstudios.apex.connect.protocol.chat.ConversationList;
import com.zyneonstudios.apex.connect.protocol.chat.DirectConversationCreate;
import com.zyneonstudios.apex.connect.protocol.chat.Message;
import com.zyneonstudios.apex.connect.protocol.chat.MessageCreate;
import com.zyneonstudios.apex.connect.protocol.chat.MessagePage;
import com.zyneonstudios.apex.connect.protocol.chat.MessageUpdate;
import com.zyneonstudios.apex.connect.protocol.chat.ReadState;
import com.zyneonstudios.apex.connect.protocol.chat.ReadUpdate;
import com.zyneonstudios.apex.connect.server.auth.ApexPrincipal;

/**
 * Endpoints for conversations and messages.
 */
@RestController
class ChatController {

    /**
     * Conversations and messages.
     */
    private final ChatService chat;

    /**
     * Creates the controller.
     *
     * @param chat conversations and messages
     */
    ChatController(ChatService chat) {
        this.chat = chat;
    }

    /**
     * Lists the conversations of the signed-in user.
     *
     * @param actor the signed-in user
     * @return the conversations
     */
    @GetMapping("/v1/conversations")
    ConversationList list(@AuthenticationPrincipal ApexPrincipal actor) {
        return chat.list(actor);
    }

    /**
     * Opens the direct conversation with a friend.
     *
     * @param actor   the signed-in user
     * @param request the friend
     * @return the conversation
     */
    @PostMapping("/v1/conversations/direct")
    Conversation openDirect(@AuthenticationPrincipal ApexPrincipal actor,
                            @RequestBody(required = false) DirectConversationCreate request) {
        return chat.openDirect(actor, request == null ? null : request.userId());
    }

    /**
     * Loads a page of messages.
     *
     * @param actor          the signed-in user
     * @param conversationId the conversation
     * @param after          messages after this {@code seq}, or {@code null}
     * @param before         messages before this {@code seq}, or {@code null}
     * @param limit          page size, or {@code null}
     * @return the page, oldest first
     */
    @GetMapping("/v1/conversations/{conversationId}/messages")
    MessagePage messages(@AuthenticationPrincipal ApexPrincipal actor, @PathVariable UUID conversationId,
                         @RequestParam(required = false) Long after, @RequestParam(required = false) Long before,
                         @RequestParam(required = false) Integer limit) {
        return chat.messages(actor, conversationId, after, before, limit);
    }

    /**
     * Sends a message.
     *
     * @param actor          the signed-in user
     * @param conversationId the conversation
     * @param request        the message
     * @return {@code 201} with the new message, or {@code 200} with the stored message for a
     *         repeated client nonce
     */
    @PostMapping("/v1/conversations/{conversationId}/messages")
    ResponseEntity<Message> send(@AuthenticationPrincipal ApexPrincipal actor, @PathVariable UUID conversationId,
                                 @RequestBody(required = false) MessageCreate request) {
        ChatService.SendResult result = chat.send(actor, conversationId, request);
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK).body(result.message());
    }

    /**
     * Marks messages as read.
     *
     * @param actor          the signed-in user
     * @param conversationId the conversation
     * @param request        the read position
     * @return the new read state
     */
    @PostMapping("/v1/conversations/{conversationId}/read")
    ReadState read(@AuthenticationPrincipal ApexPrincipal actor, @PathVariable UUID conversationId,
                   @RequestBody(required = false) ReadUpdate request) {
        return chat.read(actor, conversationId, request);
    }

    /**
     * Edits an own message.
     *
     * @param actor     the signed-in user
     * @param messageId the message
     * @param request   the new text
     * @return the edited message
     */
    @PatchMapping("/v1/messages/{messageId}")
    Message edit(@AuthenticationPrincipal ApexPrincipal actor, @PathVariable UUID messageId,
                 @RequestBody(required = false) MessageUpdate request) {
        return chat.edit(actor, messageId, request);
    }

    /**
     * Deletes an own message.
     *
     * @param actor     the signed-in user
     * @param messageId the message
     */
    @DeleteMapping("/v1/messages/{messageId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@AuthenticationPrincipal ApexPrincipal actor, @PathVariable UUID messageId) {
        chat.delete(actor, messageId);
    }
}
