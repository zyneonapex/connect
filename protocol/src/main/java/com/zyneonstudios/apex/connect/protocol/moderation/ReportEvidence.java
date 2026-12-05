package com.zyneonstudios.apex.connect.protocol.moderation;

import com.zyneonstudios.apex.connect.protocol.chat.Message;
import com.zyneonstudios.apex.connect.protocol.user.UserProfile;
import java.util.List;

/**
 * Snapshot taken when a report is created, so moderation still works after messages are
 * edited or deleted.
 *
 * @param reported the reported messages as they were at report time
 * @param context  the newest messages of the conversation at report time, oldest first
 * @param users    profiles of the reporter, the reported user and all senders in the snapshot
 */
public record ReportEvidence(List<Message> reported, List<Message> context, List<UserProfile> users) {
}
