package com.zyneonstudios.apex.connect.server.presence;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import com.zyneonstudios.apex.connect.protocol.presence.Presence;
import com.zyneonstudios.apex.connect.protocol.presence.PresenceStatus;
import com.zyneonstudios.apex.connect.protocol.presence.PresenceUpdate;
import com.zyneonstudios.apex.connect.protocol.realtime.EventTypes;
import com.zyneonstudios.apex.connect.protocol.user.PrivacyVisibility;
import com.zyneonstudios.apex.connect.protocol.user.UserSettings;
import com.zyneonstudios.apex.connect.server.realtime.ConnectionListener;
import com.zyneonstudios.apex.connect.server.realtime.EventBus;
import com.zyneonstudios.apex.connect.server.social.SocialRepository;
import com.zyneonstudios.apex.connect.server.user.UserRepository;

/**
 * Derives online status from connections and tells friends about changes. Users whose presence
 * visibility is {@code nobody} always appear offline.
 */
@Service
public class PresenceService implements ConnectionListener {

    /**
     * Online users.
     */
    private final PresenceRegistry registry;

    /**
     * Friendships, to find who is told about changes.
     */
    private final SocialRepository social;

    /**
     * Privacy settings of users.
     */
    private final UserRepository users;

    /**
     * Delivers presence events.
     */
    private final EventBus events;

    /**
     * Application clock.
     */
    private final Clock clock;

    /**
     * Creates the service.
     *
     * @param registry online users
     * @param social   friendships
     * @param users    privacy settings of users
     * @param events   delivers presence events
     * @param clock    application clock
     */
    PresenceService(PresenceRegistry registry, SocialRepository social, UserRepository users, EventBus events,
                    Clock clock) {
        this.registry = registry;
        this.social = social;
        this.users = users;
        this.events = events;
        this.clock = clock;
    }

    /**
     * Marks the user online and tells friends if the user was offline before.
     *
     * @param userId the user
     */
    @Override
    public void connectionOpened(UUID userId) {
        if (registry.connectionOpened(userId, clock.instant())) {
            announce(userId, false);
        }
    }

    /**
     * Starts the grace period when the user's last connection closed.
     *
     * @param userId the user
     */
    @Override
    public void connectionClosed(UUID userId) {
        registry.connectionClosed(userId, clock.instant());
    }

    /**
     * Marks users offline whose grace period ended and tells their friends.
     */
    @Scheduled(fixedDelay = 5_000, initialDelay = 5_000)
    void expire() {
        for (UUID userId : registry.expire(clock.instant())) {
            announce(userId, false);
        }
    }

    /**
     * Returns the presence of a user as their friends see it.
     *
     * @param userId     the user
     * @param visibility the user's presence visibility
     * @return the visible presence
     */
    public Presence visiblePresence(UUID userId, PrivacyVisibility visibility) {
        boolean online = visibility != PrivacyVisibility.NOBODY && registry.isOnline(userId);
        return new Presence(online ? PresenceStatus.ONLINE : PresenceStatus.OFFLINE);
    }

    /**
     * Tells friends about the visible presence after the user changed the presence visibility.
     *
     * @param userId the user
     */
    public void visibilityChanged(UUID userId) {
        announce(userId, true);
    }

    /**
     * Forgets a user, for example after account deletion. Friends are not told; they receive
     * {@code friend.removed} instead.
     *
     * @param userId the user
     */
    public void forget(UUID userId) {
        registry.forget(userId);
    }

    /**
     * Sends the user's visible presence to all friends.
     *
     * @param userId the user
     * @param force  {@code true} to send even if the user hides the presence (then as offline)
     */
    private void announce(UUID userId, boolean force) {
        PrivacyVisibility visibility = users.findSettings(userId)
                .map(UserSettings::presenceVisibility)
                .orElse(PrivacyVisibility.NOBODY);
        if (visibility == PrivacyVisibility.NOBODY && !force) {
            return;
        }
        List<UUID> friends = social.friendIds(userId);
        if (!friends.isEmpty()) {
            events.publish(friends, EventTypes.PRESENCE_UPDATED,
                    new PresenceUpdate(userId, visiblePresence(userId, visibility)));
        }
    }
}
