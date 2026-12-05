package com.zyneonstudios.apex.connect.protocol.auth;

import java.util.List;

/**
 * All active sessions of the current user.
 *
 * @param sessions the sessions, newest first
 */
public record SessionList(List<SessionInfo> sessions) {
}
