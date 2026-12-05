package com.zyneonstudios.apex.connect.server.social;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.zyneonstudios.apex.connect.protocol.social.Friend;
import com.zyneonstudios.apex.connect.protocol.social.FriendList;
import com.zyneonstudios.apex.connect.protocol.social.FriendRequestCreate;
import com.zyneonstudios.apex.connect.protocol.social.FriendRequestResult;
import com.zyneonstudios.apex.connect.server.auth.ApexPrincipal;

/**
 * Endpoints for friends and friend requests.
 */
@RestController
@RequestMapping("/v1/friends")
class FriendController {

    /**
     * Friend requests and friendships.
     */
    private final FriendService friends;

    /**
     * Creates the controller.
     *
     * @param friends friend requests and friendships
     */
    FriendController(FriendService friends) {
        this.friends = friends;
    }

    /**
     * Lists friends and pending requests.
     *
     * @param actor the signed-in user
     * @return friends and requests
     */
    @GetMapping
    FriendList list(@AuthenticationPrincipal ApexPrincipal actor) {
        return friends.list(actor);
    }

    /**
     * Sends a friend request.
     *
     * @param actor   the signed-in user
     * @param request the receiver
     * @return whether the request is pending or the users are friends now
     */
    @PostMapping("/requests")
    FriendRequestResult request(@AuthenticationPrincipal ApexPrincipal actor,
                                @RequestBody(required = false) FriendRequestCreate request) {
        return friends.sendRequest(actor, request);
    }

    /**
     * Accepts a pending request.
     *
     * @param actor  the signed-in user
     * @param userId sender of the request
     * @return the new friend
     */
    @PostMapping("/requests/{userId}/accept")
    Friend accept(@AuthenticationPrincipal ApexPrincipal actor, @PathVariable UUID userId) {
        return friends.accept(actor, userId);
    }

    /**
     * Declines a pending request.
     *
     * @param actor  the signed-in user
     * @param userId sender of the request
     */
    @PostMapping("/requests/{userId}/decline")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void decline(@AuthenticationPrincipal ApexPrincipal actor, @PathVariable UUID userId) {
        friends.decline(actor, userId);
    }

    /**
     * Removes a friend or cancels a request in either direction.
     *
     * @param actor  the signed-in user
     * @param userId the other user
     */
    @DeleteMapping("/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(@AuthenticationPrincipal ApexPrincipal actor, @PathVariable UUID userId) {
        friends.remove(actor, userId);
    }
}
