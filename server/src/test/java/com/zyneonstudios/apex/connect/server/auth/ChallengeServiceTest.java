package com.zyneonstudios.apex.connect.server.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;

import com.zyneonstudios.apex.connect.protocol.error.ErrorCode;
import com.zyneonstudios.apex.connect.server.MutableClock;
import com.zyneonstudios.apex.connect.server.TestProperties;
import com.zyneonstudios.apex.connect.server.error.ApexException;

/**
 * Tests for {@link ChallengeService}.
 */
class ChallengeServiceTest {

    /**
     * Clock controlled by the test.
     */
    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-05T12:00:00Z"));

    /**
     * Service under test.
     */
    private final ChallengeService service = new ChallengeService(TestProperties.defaults(), clock);

    /**
     * Creates the test.
     */
    ChallengeServiceTest() {
    }

    /**
     * A challenge can be consumed exactly once.
     */
    @Test
    void challengeIsSingleUse() {
        Challenge challenge = service.create("nex-app");
        assertTrue(challenge.serverId().matches("[0-9a-f]{40}"));
        assertEquals(challenge, service.consume(challenge.id()).orElseThrow());
        assertTrue(service.consume(challenge.id()).isEmpty());
    }

    /**
     * Expired challenges cannot be consumed.
     */
    @Test
    void expiredChallengeIsRejected() {
        Challenge challenge = service.create("nex-app");
        clock.advance(Duration.ofMinutes(3));
        assertTrue(service.consume(challenge.id()).isEmpty());
    }

    /**
     * Only configured clients may request challenges.
     */
    @Test
    void unknownClientIsRejected() {
        ApexException exception = assertThrows(ApexException.class, () -> service.create("other-app"));
        assertEquals(ErrorCode.CLIENT_NOT_ALLOWED, exception.code());
    }

    /**
     * A missing challenge id is treated like an unknown challenge.
     */
    @Test
    void missingIdIsRejected() {
        assertTrue(service.consume(null).isEmpty());
    }
}
