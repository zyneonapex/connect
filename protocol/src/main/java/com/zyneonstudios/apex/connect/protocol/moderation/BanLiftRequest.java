package com.zyneonstudios.apex.connect.protocol.moderation;

/**
 * Lifts a ban before it expires.
 *
 * @param reason optional reason, at most 500 characters
 */
public record BanLiftRequest(String reason) {
}
