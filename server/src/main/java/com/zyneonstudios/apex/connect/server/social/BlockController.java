package com.zyneonstudios.apex.connect.server.social;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.zyneonstudios.apex.connect.protocol.social.BlockList;
import com.zyneonstudios.apex.connect.server.auth.ApexPrincipal;

/**
 * Endpoints for blocks.
 */
@RestController
@RequestMapping("/v1/blocks")
class BlockController {

    /**
     * Blocks and friendships.
     */
    private final FriendService friends;

    /**
     * Creates the controller.
     *
     * @param friends blocks and friendships
     */
    BlockController(FriendService friends) {
        this.friends = friends;
    }

    /**
     * Lists blocked users.
     *
     * @param actor the signed-in user
     * @return the blocked users
     */
    @GetMapping
    BlockList list(@AuthenticationPrincipal ApexPrincipal actor) {
        return friends.blocks(actor);
    }

    /**
     * Blocks a user.
     *
     * @param actor  the signed-in user
     * @param userId the user to block
     */
    @PutMapping("/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void block(@AuthenticationPrincipal ApexPrincipal actor, @PathVariable UUID userId) {
        friends.block(actor, userId);
    }

    /**
     * Lifts a block.
     *
     * @param actor  the signed-in user
     * @param userId the blocked user
     */
    @DeleteMapping("/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void unblock(@AuthenticationPrincipal ApexPrincipal actor, @PathVariable UUID userId) {
        friends.unblock(actor, userId);
    }
}
