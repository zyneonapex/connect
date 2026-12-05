package com.zyneonstudios.apex.connect.server.social;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.zyneonstudios.apex.connect.protocol.error.ErrorCode;
import com.zyneonstudios.apex.connect.protocol.realtime.EventTypes;
import com.zyneonstudios.apex.connect.protocol.social.BlockList;
import com.zyneonstudios.apex.connect.protocol.social.BlockedUser;
import com.zyneonstudios.apex.connect.protocol.social.Friend;
import com.zyneonstudios.apex.connect.protocol.social.FriendList;
import com.zyneonstudios.apex.connect.protocol.social.FriendRequest;
import com.zyneonstudios.apex.connect.protocol.social.FriendRequestCreate;
import com.zyneonstudios.apex.connect.protocol.social.FriendRequestDirection;
import com.zyneonstudios.apex.connect.protocol.social.FriendRequestOutcome;
import com.zyneonstudios.apex.connect.protocol.social.FriendRequestResult;
import com.zyneonstudios.apex.connect.protocol.user.FriendRequestPolicy;
import com.zyneonstudios.apex.connect.protocol.user.PrivacyVisibility;
import com.zyneonstudios.apex.connect.protocol.user.UserProfile;
import com.zyneonstudios.apex.connect.protocol.user.UserRef;
import com.zyneonstudios.apex.connect.protocol.user.UserSettings;
import com.zyneonstudios.apex.connect.server.auth.ApexPrincipal;
import com.zyneonstudios.apex.connect.server.error.ApexException;
import com.zyneonstudios.apex.connect.server.presence.PresenceService;
import com.zyneonstudios.apex.connect.server.ratelimit.RateLimiter;
import com.zyneonstudios.apex.connect.server.ratelimit.RateLimits;
import com.zyneonstudios.apex.connect.server.realtime.EventBus;
import com.zyneonstudios.apex.connect.server.user.UserRecord;
import com.zyneonstudios.apex.connect.server.user.UserRepository;
import com.zyneonstudios.apex.connect.server.user.UserStatus;

/**
 * Friend requests, friendships and blocks.
 * <p>
 * Sending a request to an unknown user, a user who accepts no requests or a user with a block in
 * either direction fails with the same {@code 404}, so a request reveals nothing about the receiver.
 */
@Service
class FriendService {

    /**
     * Valid Minecraft names.
     */
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{1,16}");

    /**
     * Database access for friendships and blocks.
     */
    private final SocialRepository social;

    /**
     * Database access for users.
     */
    private final UserRepository users;

    /**
     * Presence of friends.
     */
    private final PresenceService presence;

    /**
     * Delivers events.
     */
    private final EventBus events;

    /**
     * Limits requests and block changes.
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
     * Creates the service.
     *
     * @param social       database access for friendships and blocks
     * @param users        database access for users
     * @param presence     presence of friends
     * @param events       delivers events
     * @param rateLimiter  limits requests and block changes
     * @param transactions runs database work in transactions
     * @param clock        application clock
     */
    FriendService(SocialRepository social, UserRepository users, PresenceService presence, EventBus events,
                  RateLimiter rateLimiter, TransactionTemplate transactions, Clock clock) {
        this.social = social;
        this.users = users;
        this.presence = presence;
        this.events = events;
        this.rateLimiter = rateLimiter;
        this.transactions = transactions;
        this.clock = clock;
    }

    /**
     * Lists friends and pending requests.
     *
     * @param actor the signed-in user
     * @return friends with visible presence and requests in both directions
     */
    FriendList list(ApexPrincipal actor) {
        return list(actor.userId());
    }

    /**
     * Lists friends and pending requests of a user.
     *
     * @param userId the user
     * @return friends with visible presence and requests in both directions
     */
    FriendList list(UUID userId) {
        List<Friend> friends = new ArrayList<>();
        List<FriendRequest> requests = new ArrayList<>();
        for (Relation relation : social.relations(userId)) {
            if (relation.accepted()) {
                friends.add(friend(relation));
            } else {
                requests.add(request(relation));
            }
        }
        return new FriendList(friends, requests);
    }

    /**
     * Sends a friend request. If the receiver already sent one, both become friends.
     *
     * @param actor   the sender
     * @param request the receiver
     * @return whether the request is pending or accepted
     */
    FriendRequestResult sendRequest(ApexPrincipal actor, FriendRequestCreate request) {
        rateLimiter.consume(RateLimits.FRIEND_REQUEST, actor.userId().toString());
        UserRecord target = resolveTarget(request);
        if (target.id().equals(actor.userId())) {
            throw ApexException.invalidRequest("You cannot send a friend request to yourself.");
        }
        Instant now = clock.instant();
        FriendRequestOutcome outcome = transactions.execute(status -> {
            if (social.blockedEitherWay(actor.userId(), target.id())) {
                throw userNotFound();
            }
            Optional<Friendship> existing = social.findForUpdate(actor.userId(), target.id());
            if (existing.isPresent()) {
                Friendship friendship = existing.get();
                if (friendship.accepted()) {
                    throw new ApexException(HttpStatus.CONFLICT, ErrorCode.CONFLICT, "You are already friends.");
                }
                if (friendship.requestedBy().equals(actor.userId())) {
                    return null;
                }
                social.accept(actor.userId(), target.id(), now);
                return FriendRequestOutcome.ACCEPTED;
            }
            FriendRequestPolicy policy = users.findSettings(target.id())
                    .map(UserSettings::friendRequestsFrom)
                    .orElse(FriendRequestPolicy.NOBODY);
            if (policy != FriendRequestPolicy.EVERYONE) {
                throw userNotFound();
            }
            if (!social.insertRequest(actor.userId(), target.id(), now)) {
                throw new ApexException(HttpStatus.CONFLICT, ErrorCode.CONFLICT,
                        "The relationship changed concurrently, please retry.");
            }
            return FriendRequestOutcome.PENDING;
        });
        if (outcome == FriendRequestOutcome.ACCEPTED) {
            announceFriendship(actor.userId(), target.id());
        } else if (outcome == FriendRequestOutcome.PENDING) {
            announceRequest(actor.userId(), target.id());
        }
        return new FriendRequestResult(target.toProfile(),
                outcome == null ? FriendRequestOutcome.PENDING : outcome);
    }

    /**
     * Accepts a pending request from another user.
     *
     * @param actor   the receiver of the request
     * @param otherId the sender of the request
     * @return the new friend
     */
    Friend accept(ApexPrincipal actor, UUID otherId) {
        Instant now = clock.instant();
        transactions.executeWithoutResult(status -> {
            Optional<Friendship> existing = social.findForUpdate(actor.userId(), otherId);
            if (existing.isEmpty() || existing.get().accepted() || !existing.get().requestedBy().equals(otherId)) {
                throw ApexException.notFound("No pending request from this user.");
            }
            social.accept(actor.userId(), otherId, now);
        });
        announceFriendship(actor.userId(), otherId);
        return social.relation(actor.userId(), otherId).map(this::friend)
                .orElseThrow(() -> ApexException.notFound("No pending request from this user."));
    }

    /**
     * Declines a pending request from another user.
     *
     * @param actor   the receiver of the request
     * @param otherId the sender of the request
     */
    void decline(ApexPrincipal actor, UUID otherId) {
        transactions.executeWithoutResult(status -> {
            Optional<Friendship> existing = social.findForUpdate(actor.userId(), otherId);
            if (existing.isEmpty() || existing.get().accepted() || !existing.get().requestedBy().equals(otherId)) {
                throw ApexException.notFound("No pending request from this user.");
            }
            social.delete(actor.userId(), otherId);
        });
        announceRemoval(actor.userId(), otherId, false);
    }

    /**
     * Ends a friendship, cancels an outgoing request or declines an incoming one. Does nothing if
     * there is no relation.
     *
     * @param actor   the signed-in user
     * @param otherId the other user
     */
    void remove(ApexPrincipal actor, UUID otherId) {
        Optional<Friendship> removed = transactions.execute(status -> social.delete(actor.userId(), otherId));
        removed.ifPresent(friendship -> announceRemoval(actor.userId(), otherId, friendship.accepted()));
    }

    /**
     * Lists the users the actor blocked.
     *
     * @param actor the signed-in user
     * @return the blocked users
     */
    BlockList blocks(ApexPrincipal actor) {
        return new BlockList(social.blocks(actor.userId()));
    }

    /**
     * Blocks a user and ends any friendship or request between both. The blocked user is not told
     * about the block.
     *
     * @param actor    the blocking user
     * @param targetId the user to block
     */
    void block(ApexPrincipal actor, UUID targetId) {
        rateLimiter.consume(RateLimits.BLOCK_CHANGE, actor.userId().toString());
        if (targetId.equals(actor.userId())) {
            throw ApexException.invalidRequest("You cannot block yourself.");
        }
        UserRecord target = users.findById(targetId).orElseThrow(FriendService::userNotFound);
        Instant now = clock.instant();
        /**
         * Result of the block transaction.
         *
         * @param blocked whether the block is new
         * @param removed the friendship or request that was removed, if any
         */
        record Outcome(boolean blocked, Optional<Friendship> removed) {
        }
        Outcome outcome = transactions.execute(status -> new Outcome(
                social.insertBlock(actor.userId(), targetId, now),
                social.delete(actor.userId(), targetId)));
        if (outcome.blocked()) {
            events.publish(actor.userId(), EventTypes.BLOCK_ADDED, new BlockedUser(target.toProfile(), now));
        }
        outcome.removed().ifPresent(friendship -> announceRemoval(actor.userId(), targetId, friendship.accepted()));
    }

    /**
     * Lifts a block. Does nothing if there is none.
     *
     * @param actor    the blocking user
     * @param targetId the blocked user
     */
    void unblock(ApexPrincipal actor, UUID targetId) {
        rateLimiter.consume(RateLimits.BLOCK_CHANGE, actor.userId().toString());
        if (social.deleteBlock(actor.userId(), targetId)) {
            events.publish(actor.userId(), EventTypes.BLOCK_REMOVED, new UserRef(targetId));
        }
    }

    /**
     * Resolves the receiver of a request.
     *
     * @param request the request
     * @return the receiver
     */
    private UserRecord resolveTarget(FriendRequestCreate request) {
        boolean hasId = request != null && request.userId() != null;
        boolean hasName = request != null && request.name() != null && !request.name().isBlank();
        if (hasId == hasName) {
            throw ApexException.invalidRequest("Exactly one of userId and name is required.");
        }
        if (hasName && !NAME.matcher(request.name().strip()).matches()) {
            throw ApexException.invalidRequest("name is not a valid Minecraft name.");
        }
        Optional<UserRecord> target = hasId ? users.findById(request.userId())
                : users.findActiveByName(request.name().strip());
        return target.filter(user -> user.status() == UserStatus.ACTIVE).orElseThrow(FriendService::userNotFound);
    }

    /**
     * Sends {@code friend.request.created} to both users.
     *
     * @param senderId   sender of the request
     * @param receiverId receiver of the request
     */
    private void announceRequest(UUID senderId, UUID receiverId) {
        social.relation(senderId, receiverId).ifPresent(relation ->
                events.publish(senderId, EventTypes.FRIEND_REQUEST_CREATED, request(relation)));
        social.relation(receiverId, senderId).ifPresent(relation ->
                events.publish(receiverId, EventTypes.FRIEND_REQUEST_CREATED, request(relation)));
    }

    /**
     * Sends {@code friend.added} to both users, each with the other one's view.
     *
     * @param a one user
     * @param b the other user
     */
    private void announceFriendship(UUID a, UUID b) {
        social.relation(a, b).ifPresent(relation -> events.publish(a, EventTypes.FRIEND_ADDED, friend(relation)));
        social.relation(b, a).ifPresent(relation -> events.publish(b, EventTypes.FRIEND_ADDED, friend(relation)));
    }

    /**
     * Sends {@code friend.removed} or {@code friend.request.removed} to both users.
     *
     * @param a        one user
     * @param b        the other user
     * @param accepted whether a friendship (rather than a request) ended
     */
    private void announceRemoval(UUID a, UUID b, boolean accepted) {
        String type = accepted ? EventTypes.FRIEND_REMOVED : EventTypes.FRIEND_REQUEST_REMOVED;
        events.publish(a, type, new UserRef(b));
        events.publish(b, type, new UserRef(a));
    }

    /**
     * Converts an accepted relation.
     *
     * @param relation the relation
     * @return the friend with visible presence
     */
    private Friend friend(Relation relation) {
        UserProfile other = relation.other();
        PrivacyVisibility visibility = relation.presenceVisibility();
        return new Friend(other, relation.acceptedAt(), presence.visiblePresence(other.id(), visibility));
    }

    /**
     * Converts a pending relation.
     *
     * @param relation the relation
     * @return the request
     */
    private static FriendRequest request(Relation relation) {
        return new FriendRequest(relation.other(),
                relation.incoming() ? FriendRequestDirection.INCOMING : FriendRequestDirection.OUTGOING,
                relation.createdAt());
    }

    /**
     * Creates the uniform error for unknown or unreachable users.
     *
     * @return the {@code 404} exception
     */
    private static ApexException userNotFound() {
        return ApexException.notFound("User not found.");
    }
}
