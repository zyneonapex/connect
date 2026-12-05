package com.zyneonstudios.apex.connect.server.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Generates and hashes opaque tokens.
 */
final class OpaqueTokens {

    /**
     * Number of random bytes per token (256 bits).
     */
    private static final int TOKEN_BYTES = 32;

    /**
     * Length of the base64url part of a token.
     */
    static final int ENCODED_LENGTH = 43;

    /**
     * Source of randomness for tokens and server ids.
     */
    private static final SecureRandom RANDOM = new SecureRandom();

    /**
     * Prevents instantiation of this utility class.
     */
    private OpaqueTokens() {
    }

    /**
     * Generates a new random token.
     *
     * @param prefix prefix that identifies the token type
     * @return the token, prefix followed by 43 base64url characters
     */
    static String generate(String prefix) {
        byte[] bytes = new byte[TOKEN_BYTES];
        RANDOM.nextBytes(bytes);
        return prefix + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * Generates random bytes encoded as lowercase hex.
     *
     * @param length number of random bytes
     * @return the hex string, twice as long as {@code length}
     */
    static String randomHex(int length) {
        byte[] bytes = new byte[length];
        RANDOM.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    /**
     * Checks whether a string has the shape of a token with the given prefix.
     *
     * @param token  the string to check, may be {@code null}
     * @param prefix expected prefix
     * @return {@code true} if prefix and length match and only base64url characters follow
     */
    static boolean hasShape(String token, String prefix) {
        if (token == null || token.length() != prefix.length() + ENCODED_LENGTH || !token.startsWith(prefix)) {
            return false;
        }
        for (int i = prefix.length(); i < token.length(); i++) {
            char c = token.charAt(i);
            boolean valid = (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')
                    || c == '-' || c == '_';
            if (!valid) {
                return false;
            }
        }
        return true;
    }

    /**
     * Hashes a token for storage and lookup.
     *
     * @param token the token
     * @return the SHA-256 hash of the token's UTF-8 bytes
     */
    static byte[] hash(String token) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
