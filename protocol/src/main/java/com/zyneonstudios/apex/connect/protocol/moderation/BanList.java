package com.zyneonstudios.apex.connect.protocol.moderation;

import java.util.List;

/**
 * A list of bans.
 *
 * @param bans the bans, newest first
 */
public record BanList(List<Ban> bans) {
}
