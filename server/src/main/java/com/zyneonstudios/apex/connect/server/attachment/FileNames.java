package com.zyneonstudios.apex.connect.server.attachment;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Sanitizes file names and derives types from extensions.
 */
final class FileNames {

    /**
     * Maximum length of a file name.
     */
    static final int MAX_LENGTH = 255;

    /**
     * Extensions that are never accepted, regardless of the resource policy.
     */
    static final Set<String> BLOCKED_EXTENSIONS = Set.of(
            "exe", "msi", "bat", "cmd", "ps1", "vbs", "scr", "com", "lnk", "sh", "app", "dmg", "pkg", "deb", "rpm");

    /**
     * Media types by extension; everything else is {@code application/octet-stream}.
     */
    private static final Map<String, String> CONTENT_TYPES = Map.ofEntries(
            Map.entry("png", "image/png"),
            Map.entry("jpg", "image/jpeg"),
            Map.entry("jpeg", "image/jpeg"),
            Map.entry("gif", "image/gif"),
            Map.entry("webp", "image/webp"),
            Map.entry("txt", "text/plain"),
            Map.entry("log", "text/plain"),
            Map.entry("json", "application/json"),
            Map.entry("zip", "application/zip"),
            Map.entry("jar", "application/java-archive"));

    /**
     * Media types that may be loaded through signed preview links.
     */
    static final Set<String> PREVIEW_TYPES = Set.of("image/png", "image/jpeg", "image/gif", "image/webp");

    /**
     * Prevents instantiation of this utility class.
     */
    private FileNames() {
    }

    /**
     * Decodes and sanitizes a file name from the upload header: no path separators, no control or
     * reserved characters, no leading or trailing dots and spaces, at most {@link #MAX_LENGTH}
     * characters.
     *
     * @param encoded the percent-encoded name, may be {@code null}
     * @return the sanitized name, or {@code null} if nothing usable is left
     */
    static String sanitize(String encoded) {
        if (encoded == null) {
            return null;
        }
        String decoded;
        try {
            decoded = URLDecoder.decode(encoded.replace("+", "%2B"), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return null;
        }
        StringBuilder cleaned = new StringBuilder(decoded.length());
        decoded.codePoints().forEach(codePoint -> {
            if (Character.isISOControl(codePoint) || "/\\:*?\"<>|".indexOf(codePoint) >= 0
                    || Character.getType(codePoint) == Character.FORMAT) {
                cleaned.append('_');
            } else {
                cleaned.appendCodePoint(codePoint);
            }
        });
        String name = cleaned.toString().replaceAll("^[ .]+|[ .]+$", "");
        if (name.length() > MAX_LENGTH) {
            String extension = extension(name);
            int keep = MAX_LENGTH - (extension.isEmpty() ? 0 : extension.length() + 1);
            name = name.substring(0, Math.max(1, keep)) + (extension.isEmpty() ? "" : "." + extension);
        }
        return name.isEmpty() ? null : name;
    }

    /**
     * Returns the lowercase extension of a name.
     *
     * @param name the file name
     * @return the extension without dot, or an empty string
     */
    static String extension(String name) {
        int dot = name.lastIndexOf('.');
        return dot < 0 || dot == name.length() - 1 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    /**
     * Derives the media type from a file name.
     *
     * @param name the file name
     * @return the media type
     */
    static String contentType(String name) {
        return CONTENT_TYPES.getOrDefault(extension(name), "application/octet-stream");
    }

    /**
     * Checks whether a file name has a blocked extension.
     *
     * @param name the file name
     * @return {@code true} if blocked
     */
    static boolean blocked(String name) {
        return BLOCKED_EXTENSIONS.contains(extension(name));
    }
}
