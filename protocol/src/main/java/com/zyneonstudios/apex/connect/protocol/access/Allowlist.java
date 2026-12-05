package com.zyneonstudios.apex.connect.protocol.access;

import java.util.List;

/**
 * The allowlist.
 *
 * @param entries all entries, newest first
 */
public record Allowlist(List<AllowlistEntry> entries) {
}
