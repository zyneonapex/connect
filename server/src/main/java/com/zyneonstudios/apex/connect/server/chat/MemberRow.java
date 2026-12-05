package com.zyneonstudios.apex.connect.server.chat;

import java.util.UUID;

import com.zyneonstudios.apex.connect.protocol.user.UserProfile;

/**
 * A member of a conversation with profile.
 *
 * @param conversationId the conversation
 * @param user           profile of the member
 * @param lastReadSeq    read position of the member
 */
record MemberRow(UUID conversationId, UserProfile user, long lastReadSeq) {
}
