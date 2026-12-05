package com.zyneonstudios.apex.connect.protocol.social;

import java.util.List;

/**
 * Users blocked by the signed-in user ({@code GET /v1/blocks}).
 *
 * @param blocks the blocked users, newest first
 */
public record BlockList(List<BlockedUser> blocks) {
}
