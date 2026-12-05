package com.zyneonstudios.apex.connect.server.chat;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.zyneonstudios.apex.connect.protocol.attachment.AttachmentHeaders;
import com.zyneonstudios.apex.connect.protocol.chat.Conversation;
import com.zyneonstudios.apex.connect.protocol.chat.ConversationKind;
import com.zyneonstudios.apex.connect.protocol.chat.ConversationList;
import com.zyneonstudios.apex.connect.protocol.chat.ConversationMember;
import com.zyneonstudios.apex.connect.protocol.chat.Message;
import com.zyneonstudios.apex.connect.protocol.chat.MessageCreate;
import com.zyneonstudios.apex.connect.protocol.chat.MessageKind;
import com.zyneonstudios.apex.connect.protocol.chat.MessageLimits;
import com.zyneonstudios.apex.connect.protocol.chat.MessagePage;
import com.zyneonstudios.apex.connect.protocol.chat.MessageUpdate;
import com.zyneonstudios.apex.connect.protocol.chat.ReadState;
import com.zyneonstudios.apex.connect.protocol.chat.ReadUpdate;
import com.zyneonstudios.apex.connect.protocol.error.ErrorCode;
import com.zyneonstudios.apex.connect.protocol.realtime.EventTypes;
import com.zyneonstudios.apex.connect.server.attachment.AttachmentFiles;
import com.zyneonstudios.apex.connect.server.attachment.AttachmentRepository;
import com.zyneonstudios.apex.connect.server.auth.ApexPrincipal;
import com.zyneonstudios.apex.connect.server.error.ApexException;
import com.zyneonstudios.apex.connect.server.ratelimit.RateLimiter;
import com.zyneonstudios.apex.connect.server.ratelimit.RateLimits;
import com.zyneonstudios.apex.connect.server.realtime.EventBus;
import com.zyneonstudios.apex.connect.server.social.SocialRepository;

/**
 * Conversations and messages.
 * <p>
 * Direct messages are only allowed between friends. A conversation whose friendship ended stays
 * readable; sending and editing fail with {@code 403 not_friends}, deleting own messages still
 * works.
 */
@Service
public class ChatService {

    /**
     * Database access for conversations and messages.
     */
    private final ChatRepository chat;

    /**
     * Friendships, for the friends-only rule.
     */
    private final SocialRepository social;

    /**
     * Delivers events.
     */
    private final EventBus events;

    /**
     * Limits sending and editing.
     */
    private final RateLimiter rateLimiter;

    /**
     * Runs database work in transactions.
     */
    private final TransactionTemplate transactions;

    /**
     * Application clock.
     */
    private final Clock clock;

    /**
     * Builds messages with attachments.
     */
    private final MessageViews views;

    /**
     * Database access for attachments.
     */
    private final AttachmentRepository attachments;

    /**
     * Deletes files of deleted messages.
     */
    private final AttachmentFiles attachmentFiles;

    /**
     * Creates the service.
     *
     * @param chat            database access for conversations and messages
     * @param social          friendships
     * @param events          delivers events
     * @param rateLimiter     limits sending and editing
     * @param transactions    runs database work in transactions
     * @param clock           application clock
     * @param views           builds messages with attachments
     * @param attachments     database access for attachments
     * @param attachmentFiles deletes files of deleted messages
     */
    ChatService(ChatRepository chat, SocialRepository social, EventBus events, RateLimiter rateLimiter,
                TransactionTemplate transactions, Clock clock, MessageViews views, AttachmentRepository attachments,
                AttachmentFiles attachmentFiles) {
        this.chat = chat;
        this.social = social;
        this.events = events;
        this.rateLimiter = rateLimiter;
        this.transactions = transactions;
        this.clock = clock;
        this.views = views;
        this.attachments = attachments;
        this.attachmentFiles = attachmentFiles;
    }

    /**
     * Lists the conversations of a user.
     *
     * @param actor the signed-in user
     * @return the conversations, most recently active first
     */
    ConversationList list(ApexPrincipal actor) {
        return new ConversationList(load(actor.userId(), null));
    }

    /**
     * Lists the conversations of a user, for the data export.
     *
     * @param userId the user
     * @return the conversations
     */
    List<Conversation> conversationsOf(UUID userId) {
        return load(userId, null);
    }

    /**
     * Lists all messages a user sent, for the data export.
     *
     * @param userId the user
     * @return the messages, oldest first
     */
    List<Message> sentBy(UUID userId) {
        return views.view(chat.sentBy(userId), userId);
    }

    /**
     * Opens the direct conversation with a friend. An existing conversation is also returned after
     * the friendship ended, but a new one is only created between friends.
     *
     * @param actor   the signed-in user
     * @param otherId the other user
     * @return the conversation
     */
    Conversation openDirect(ApexPrincipal actor, UUID otherId) {
        if (otherId == null) {
            throw ApexException.invalidRequest("userId is required.");
        }
        if (otherId.equals(actor.userId())) {
            throw ApexException.invalidRequest("You cannot open a conversation with yourself.");
        }
        String key = directKey(actor.userId(), otherId);
        Optional<UUID> existing = chat.findDirect(key)
                .filter(id -> chat.memberIds(id).contains(actor.userId()));
        UUID id = existing.orElseGet(() -> {
            if (!social.areFriends(actor.userId(), otherId)) {
                throw notFriends();
            }
            return transactions.execute(status -> chat.createDirect(key, actor.userId(), otherId, clock.instant()));
        });
        return load(actor.userId(), id).getFirst();
    }

    /**
     * Loads a page of messages.
     *
     * @param actor          the signed-in user
     * @param conversationId the conversation
     * @param after          return messages after this {@code seq}, oldest first, or {@code null}
     * @param before         return messages before this {@code seq}, or {@code null}
     * @param limit          page size, or {@code null} for the default
     * @return the page, oldest first
     */
    MessagePage messages(ApexPrincipal actor, UUID conversationId, Long after, Long before, Integer limit) {
        requireMember(actor.userId(), conversationId);
        if (after != null && before != null) {
            throw ApexException.invalidRequest("Use either after or before, not both.");
        }
        int size = limit == null ? MessageLimits.DEFAULT_PAGE_SIZE : limit;
        if (size < 1 || size > MessageLimits.MAX_PAGE_SIZE) {
            throw ApexException.invalidRequest("limit must be 1 to " + MessageLimits.MAX_PAGE_SIZE + ".");
        }
        List<MessageRow> rows;
        boolean hasMore;
        if (after != null) {
            rows = chat.after(conversationId, after, size + 1);
            hasMore = rows.size() > size;
            rows = rows.subList(0, Math.min(size, rows.size()));
        } else {
            rows = new ArrayList<>(chat.before(conversationId, before == null ? Long.MAX_VALUE : before, size + 1));
            hasMore = rows.size() > size;
            rows = new ArrayList<>(rows.subList(0, Math.min(size, rows.size())));
            Collections.reverse(rows);
        }
        return new MessagePage(views.view(rows, actor.userId()), hasMore);
    }

    /**
     * Sends a text message, optionally with attachments. Sending again with the same client nonce
     * returns the stored message.
     *
     * @param actor          the sender
     * @param conversationId the conversation
     * @param request        the message
     * @return the message and whether it was created by this call
     */
    SendResult send(ApexPrincipal actor, UUID conversationId, MessageCreate request) {
        if (request == null || request.clientNonce() == null) {
            throw ApexException.invalidRequest("clientNonce is required.");
        }
        List<UUID> attachmentIds = request.attachmentIds() == null ? List.of()
                : List.copyOf(new LinkedHashSet<>(request.attachmentIds()));
        if (attachmentIds.size() > AttachmentHeaders.MAX_PER_MESSAGE) {
            throw ApexException.invalidRequest("At most " + AttachmentHeaders.MAX_PER_MESSAGE
                    + " attachments per message.");
        }
        String body = attachmentIds.isEmpty() || (request.body() != null && !request.body().isEmpty())
                ? requireBody(request.body()) : null;
        Optional<MessageRow> duplicate = chat.findByNonce(actor.userId(), request.clientNonce());
        if (duplicate.isPresent()) {
            return existing(duplicate.get(), conversationId, actor);
        }
        List<UUID> members = requireMember(actor.userId(), conversationId);
        requireCanSend(actor.userId(), conversationId, members);
        if (request.replyTo() != null && chat.findMessages(conversationId, List.of(request.replyTo())).isEmpty()) {
            throw ApexException.invalidRequest("replyTo must be a message of this conversation.");
        }
        rateLimiter.consume(RateLimits.MESSAGE_BURST, actor.userId().toString());
        rateLimiter.consume(RateLimits.MESSAGE_SUSTAINED, actor.userId().toString());
        Instant now = clock.instant();
        MessageRow stored;
        try {
            stored = transactions.execute(status -> {
                long seq = chat.lockForAppend(conversationId);
                if (chat.findByNonce(actor.userId(), request.clientNonce()).isPresent()) {
                    return null;
                }
                MessageRow appended = chat.append(conversationId, seq + 1, actor.userId(), MessageKind.TEXT, body,
                        request.clientNonce(), request.replyTo(), now);
                if (!attachmentIds.isEmpty() && attachments.attach(attachmentIds, appended.id(), actor.userId(),
                        conversationId, now) != attachmentIds.size()) {
                    throw ApexException.invalidRequest("Attachments must be own, ready files of this conversation "
                            + "that are not attached to another message.");
                }
                return appended;
            });
        } catch (DuplicateKeyException e) {
            stored = null;
        }
        if (stored == null) {
            MessageRow raced = chat.findByNonce(actor.userId(), request.clientNonce()).orElseThrow();
            return existing(raced, conversationId, actor);
        }
        publish(members, EventTypes.MESSAGE_CREATED, stored);
        return new SendResult(views.view(stored, actor.userId()), true);
    }

    /**
     * Edits the text of an own message.
     *
     * @param actor     the sender
     * @param messageId the message
     * @param request   the new text
     * @return the edited message
     */
    Message edit(ApexPrincipal actor, UUID messageId, MessageUpdate request) {
        String body = requireBody(request == null ? null : request.body());
        MessageRow message = requireOwnMessage(actor.userId(), messageId);
        if (message.deletedAt() != null) {
            throw new ApexException(HttpStatus.CONFLICT, ErrorCode.CONFLICT, "The message was deleted.");
        }
        if (message.kind() != MessageKind.TEXT) {
            throw ApexException.invalidRequest("Only text messages can be edited.");
        }
        List<UUID> members = requireMember(actor.userId(), message.conversationId());
        requireCanSend(actor.userId(), message.conversationId(), members);
        rateLimiter.consume(RateLimits.MESSAGE_CHANGE, actor.userId().toString());
        MessageRow edited = chat.edit(messageId, actor.userId(), body, clock.instant())
                .orElseThrow(() -> new ApexException(HttpStatus.CONFLICT, ErrorCode.CONFLICT, "The message was deleted."));
        publish(members, EventTypes.MESSAGE_UPDATED, edited);
        return views.view(edited, actor.userId());
    }

    /**
     * Deletes an own message, leaving a tombstone. Deleting a deleted message does nothing.
     *
     * @param actor     the sender
     * @param messageId the message
     */
    void delete(ApexPrincipal actor, UUID messageId) {
        MessageRow message = requireOwnMessage(actor.userId(), messageId);
        if (message.deletedAt() != null) {
            return;
        }
        rateLimiter.consume(RateLimits.MESSAGE_CHANGE, actor.userId().toString());
        chat.tombstone(messageId, actor.userId(), clock.instant()).ifPresent(tombstone -> {
            attachmentFiles.deleteForMessage(messageId);
            publish(chat.memberIds(message.conversationId()), EventTypes.MESSAGE_DELETED, tombstone);
        });
    }

    /**
     * Moves the read position of the user forward and tells all members.
     *
     * @param actor          the signed-in user
     * @param conversationId the conversation
     * @param request        the read position
     * @return the new read state
     */
    ReadState read(ApexPrincipal actor, UUID conversationId, ReadUpdate request) {
        if (request == null || request.seq() < 0) {
            throw ApexException.invalidRequest("seq must not be negative.");
        }
        long[] positions = chat.markRead(conversationId, actor.userId(), request.seq())
                .orElseThrow(ChatService::conversationNotFound);
        ReadState state = new ReadState(conversationId, actor.userId(), positions[1]);
        if (positions[1] != positions[0]) {
            events.publish(chat.memberIds(conversationId), EventTypes.CONVERSATION_READ, state);
        }
        return state;
    }

    /**
     * Checks that a user may currently send to a conversation, for typing indicators.
     *
     * @param userId         the user
     * @param conversationId the conversation
     * @return the other members
     */
    public List<UUID> otherMembersIfCanSend(UUID userId, UUID conversationId) {
        List<UUID> members = requireMember(userId, conversationId);
        requireCanSend(userId, conversationId, members);
        return members.stream().filter(member -> !member.equals(userId)).toList();
    }

    /**
     * Checks membership in a conversation.
     *
     * @param userId         the user
     * @param conversationId the conversation
     * @return all member ids
     */
    private List<UUID> requireMember(UUID userId, UUID conversationId) {
        List<UUID> members = chat.memberIds(conversationId);
        if (!members.contains(userId)) {
            throw conversationNotFound();
        }
        return members;
    }

    /**
     * Applies the friends-only rule to direct conversations.
     *
     * @param userId         the sender
     * @param conversationId the conversation
     * @param members        its members
     */
    private void requireCanSend(UUID userId, UUID conversationId, List<UUID> members) {
        if (!canSend(userId, chat.kind(conversationId).orElse(ConversationKind.DIRECT), members)) {
            throw notFriends();
        }
    }

    /**
     * Decides whether a member may send to a conversation.
     *
     * @param userId  the member
     * @param kind    kind of the conversation
     * @param members all members
     * @return {@code true} if sending is allowed
     */
    private boolean canSend(UUID userId, ConversationKind kind, List<UUID> members) {
        if (kind != ConversationKind.DIRECT) {
            return false;
        }
        List<UUID> others = members.stream().filter(member -> !member.equals(userId)).toList();
        return others.size() == 1 && social.areFriends(userId, others.getFirst());
    }

    /**
     * Loads an own message.
     *
     * @param userId    the sender
     * @param messageId the message
     * @return the message
     */
    private MessageRow requireOwnMessage(UUID userId, UUID messageId) {
        MessageRow message = chat.findMessage(messageId)
                .filter(row -> chat.memberIds(row.conversationId()).contains(userId))
                .orElseThrow(() -> ApexException.notFound("Message not found."));
        if (!userId.equals(message.senderId())) {
            throw new ApexException(HttpStatus.FORBIDDEN, ErrorCode.FORBIDDEN, "You can only change your own messages.");
        }
        return message;
    }

    /**
     * Returns a message that was already stored for a client nonce.
     *
     * @param row            the stored message
     * @param conversationId the conversation of the request
     * @param actor          the sender
     * @return the stored message, not created by this call
     */
    private SendResult existing(MessageRow row, UUID conversationId, ApexPrincipal actor) {
        if (!row.conversationId().equals(conversationId)) {
            throw new ApexException(HttpStatus.CONFLICT, ErrorCode.CONFLICT,
                    "The clientNonce was already used in another conversation.");
        }
        return new SendResult(views.view(row, actor.userId()), false);
    }

    /**
     * Sends a message event to every member with that member's view of the message.
     *
     * @param members receivers
     * @param type    event type
     * @param row     the message
     */
    private void publish(List<UUID> members, String type, MessageRow row) {
        for (UUID member : members) {
            events.publish(member, type, views.view(row, member));
        }
    }

    /**
     * Loads conversations with members and last message.
     *
     * @param userId the user
     * @param id     only this conversation, or {@code null}
     * @return the conversations
     */
    private List<Conversation> load(UUID userId, UUID id) {
        List<ConversationRow> rows = chat.conversationsOf(userId, id);
        List<UUID> ids = rows.stream().map(ConversationRow::id).toList();
        Map<UUID, List<MemberRow>> members = chat.members(ids);
        Map<UUID, MessageRow> last = chat.lastMessages(ids);
        List<Conversation> result = new ArrayList<>(rows.size());
        for (ConversationRow row : rows) {
            List<MemberRow> memberRows = members.getOrDefault(row.id(), List.of());
            List<UUID> memberIds = memberRows.stream().map(member -> member.user().id()).toList();
            MessageRow lastMessage = last.get(row.id());
            result.add(new Conversation(
                    row.id(),
                    row.kind(),
                    memberRows.stream().map(member -> new ConversationMember(member.user(), member.lastReadSeq()))
                            .toList(),
                    row.lastSeq(),
                    row.lastReadSeq(),
                    row.unreadCount(),
                    lastMessage == null ? null : views.view(lastMessage, userId),
                    canSend(userId, row.kind(), memberIds),
                    row.createdAt()));
        }
        if (id != null && result.isEmpty()) {
            throw conversationNotFound();
        }
        return result;
    }

    /**
     * Validates a message text.
     *
     * @param body the text
     * @return the text
     */
    private static String requireBody(String body) {
        if (body == null || body.isBlank() || body.length() > MessageLimits.MAX_BODY_LENGTH) {
            throw ApexException.invalidRequest("body must be 1 to " + MessageLimits.MAX_BODY_LENGTH + " characters.");
        }
        return body;
    }

    /**
     * Builds the unique key of a direct conversation.
     *
     * @param a one user
     * @param b the other user
     * @return the key, {@code low:high}
     */
    static String directKey(UUID a, UUID b) {
        return SocialRepository.low(a, b) + ":" + SocialRepository.high(a, b);
    }

    /**
     * Creates the error for conversations the user cannot see.
     *
     * @return the {@code 404} exception
     */
    private static ApexException conversationNotFound() {
        return ApexException.notFound("Conversation not found.");
    }

    /**
     * Creates the error for the friends-only rule.
     *
     * @return the {@code 403 not_friends} exception
     */
    private static ApexException notFriends() {
        return new ApexException(HttpStatus.FORBIDDEN, ErrorCode.NOT_FRIENDS,
                "Direct messages are only possible between friends.");
    }

    /**
     * Result of sending a message.
     *
     * @param message the message
     * @param created whether this call created it
     */
    record SendResult(Message message, boolean created) {
    }
}
