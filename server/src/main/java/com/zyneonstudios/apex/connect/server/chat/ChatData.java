package com.zyneonstudios.apex.connect.server.chat;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.zyneonstudios.apex.connect.server.user.PersonalData;

/**
 * Conversations and sent messages in the data export. On account deletion the direct conversations
 * are detached from their pair key; the database removes the memberships and keeps the messages
 * without a sender.
 */
@Component
class ChatData implements PersonalData {

    /**
     * Conversations and messages.
     */
    private final ChatService chat;

    /**
     * Database access for conversations.
     */
    private final ChatRepository repository;

    /**
     * Creates the component.
     *
     * @param chat       conversations and messages
     * @param repository database access for conversations
     */
    ChatData(ChatService chat, ChatRepository repository) {
        this.chat = chat;
        this.repository = repository;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String exportFileName() {
        return "messages.json";
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Object export(UUID userId) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("conversations", chat.conversationsOf(userId));
        data.put("sentMessages", chat.sentBy(userId));
        return data;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void beforeAccountDeletion(UUID userId) {
        repository.retireDirectConversations(userId);
    }
}
