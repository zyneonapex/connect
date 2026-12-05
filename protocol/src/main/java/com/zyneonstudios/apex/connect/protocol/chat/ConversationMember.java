package com.zyneonstudios.apex.connect.protocol.chat;

import com.zyneonstudios.apex.connect.protocol.user.UserProfile;

/**
 * A member of a conversation.
 *
 * @param user        the member
 * @param lastReadSeq highest {@code seq} the member has read
 */
public record ConversationMember(UserProfile user, long lastReadSeq) {
}
