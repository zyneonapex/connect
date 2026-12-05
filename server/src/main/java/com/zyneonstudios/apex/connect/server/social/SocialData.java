package com.zyneonstudios.apex.connect.server.social;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.zyneonstudios.apex.connect.protocol.realtime.EventTypes;
import com.zyneonstudios.apex.connect.protocol.user.UserRef;
import com.zyneonstudios.apex.connect.server.presence.PresenceService;
import com.zyneonstudios.apex.connect.server.realtime.EventBus;
import com.zyneonstudios.apex.connect.server.user.PersonalData;

/**
 * Friends, requests and blocks in the data export. Before an account is deleted, friends and
 * users with pending requests are told that the relation ended.
 */
@Component
class SocialData implements PersonalData {

    /**
     * Database access for friendships and blocks.
     */
    private final SocialRepository social;

    /**
     * Friend list with presence.
     */
    private final FriendService friends;

    /**
     * Presence of the deleted user.
     */
    private final PresenceService presence;

    /**
     * Delivers removal events.
     */
    private final EventBus events;

    /**
     * Creates the component.
     *
     * @param social   database access for friendships and blocks
     * @param friends  friend list with presence
     * @param presence presence of the deleted user
     * @param events   delivers removal events
     */
    SocialData(SocialRepository social, FriendService friends, PresenceService presence, EventBus events) {
        this.social = social;
        this.friends = friends;
        this.presence = presence;
        this.events = events;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String exportFileName() {
        return "friends.json";
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Object export(UUID userId) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("friends", friends.list(userId));
        data.put("blocks", social.blocks(userId));
        return data;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void beforeAccountDeletion(UUID userId) {
        presence.forget(userId);
        for (Relation relation : social.relations(userId)) {
            events.publish(relation.other().id(),
                    relation.accepted() ? EventTypes.FRIEND_REMOVED : EventTypes.FRIEND_REQUEST_REMOVED,
                    new UserRef(userId));
        }
    }
}
