package com.zyneonstudios.apex.connect.server.chat;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.zyneonstudios.apex.connect.protocol.chat.Typing;
import com.zyneonstudios.apex.connect.protocol.chat.TypingRequest;
import com.zyneonstudios.apex.connect.protocol.realtime.EventTypes;
import com.zyneonstudios.apex.connect.server.auth.ApexPrincipal;
import com.zyneonstudios.apex.connect.server.error.ApexException;
import com.zyneonstudios.apex.connect.server.ratelimit.RateLimiter;
import com.zyneonstudios.apex.connect.server.ratelimit.RateLimits;
import com.zyneonstudios.apex.connect.server.realtime.ClientOperation;
import com.zyneonstudios.apex.connect.server.realtime.EventBus;

/**
 * Forwards typing indicators to the other members of a conversation. Indicators beyond the rate
 * limit are dropped silently.
 */
@Component
class TypingOperation implements ClientOperation<TypingRequest> {

    /**
     * Membership and friends-only checks.
     */
    private final ChatService chat;

    /**
     * Delivers the indicator.
     */
    private final EventBus events;

    /**
     * Limits indicators per user.
     */
    private final RateLimiter rateLimiter;

    /**
     * Creates the operation.
     *
     * @param chat        membership and friends-only checks
     * @param events      delivers the indicator
     * @param rateLimiter limits indicators per user
     */
    TypingOperation(ChatService chat, EventBus events, RateLimiter rateLimiter) {
        this.chat = chat;
        this.events = events;
        this.rateLimiter = rateLimiter;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String type() {
        return EventTypes.TYPING;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Class<TypingRequest> dataType() {
        return TypingRequest.class;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void handle(ApexPrincipal caller, TypingRequest data) {
        if (data == null || data.conversationId() == null) {
            throw ApexException.invalidRequest("conversationId is required.");
        }
        List<UUID> others = chat.otherMembersIfCanSend(caller.userId(), data.conversationId());
        if (rateLimiter.tryConsume(RateLimits.TYPING, caller.userId().toString()).isPresent()) {
            return;
        }
        events.publish(others, EventTypes.TYPING, new Typing(data.conversationId(), caller.userId()));
    }
}
