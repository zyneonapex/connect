package com.zyneonstudios.apex.connect.server.auth;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.zyneonstudios.apex.connect.protocol.ApexProtocol;

/**
 * Tests for {@link OpaqueTokens} and input normalization in {@link AuthService}.
 */
class OpaqueTokensTest {

    /**
     * Creates the test.
     */
    OpaqueTokensTest() {
    }

    /**
     * Generated tokens have the expected shape and are unique.
     */
    @Test
    void generatesWellFormedUniqueTokens() {
        String first = OpaqueTokens.generate(ApexProtocol.REFRESH_TOKEN_PREFIX);
        String second = OpaqueTokens.generate(ApexProtocol.REFRESH_TOKEN_PREFIX);
        assertTrue(OpaqueTokens.hasShape(first, ApexProtocol.REFRESH_TOKEN_PREFIX));
        assertNotEquals(first, second);
    }

    /**
     * Malformed tokens are rejected before any lookup.
     */
    @Test
    void rejectsMalformedTokens() {
        String token = OpaqueTokens.generate(ApexProtocol.ACCESS_TOKEN_PREFIX);
        assertFalse(OpaqueTokens.hasShape(null, ApexProtocol.ACCESS_TOKEN_PREFIX));
        assertFalse(OpaqueTokens.hasShape(token, ApexProtocol.REFRESH_TOKEN_PREFIX));
        assertFalse(OpaqueTokens.hasShape(token + "x", ApexProtocol.ACCESS_TOKEN_PREFIX));
        assertFalse(OpaqueTokens.hasShape(token.substring(0, token.length() - 1) + "=",
                ApexProtocol.ACCESS_TOKEN_PREFIX));
    }

    /**
     * Hashes are deterministic SHA-256 values.
     */
    @Test
    void hashesDeterministically() {
        String token = OpaqueTokens.generate(ApexProtocol.ACCESS_TOKEN_PREFIX);
        assertEquals(32, OpaqueTokens.hash(token).length);
        assertArrayEquals(OpaqueTokens.hash(token), OpaqueTokens.hash(token));
    }

    /**
     * Server ids are lowercase hex of the requested length.
     */
    @Test
    void generatesHexServerIds() {
        String serverId = OpaqueTokens.randomHex(20);
        assertTrue(serverId.matches("[0-9a-f]{40}"));
    }

    /**
     * Device names are cleaned up and shortened.
     */
    @Test
    void normalizesDeviceNames() {
        assertNull(AuthService.normalizeDeviceName(null));
        assertNull(AuthService.normalizeDeviceName("  \t "));
        assertEquals("My PC", AuthService.normalizeDeviceName("  My\u0000 PC\n"));
        assertEquals(64, AuthService.normalizeDeviceName("x".repeat(100)).length());
    }
}
