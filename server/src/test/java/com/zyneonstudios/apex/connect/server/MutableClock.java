package com.zyneonstudios.apex.connect.server;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

/**
 * A clock for tests that only moves when told to.
 */
public final class MutableClock extends Clock {

    /**
     * The current instant.
     */
    private Instant now;

    /**
     * Creates a clock at the given instant.
     *
     * @param start the initial instant
     */
    public MutableClock(Instant start) {
        this.now = start;
    }

    /**
     * Moves the clock forward.
     *
     * @param duration how far to move
     */
    public void advance(Duration duration) {
        now = now.plus(duration);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public ZoneId getZone() {
        return ZoneOffset.UTC;
    }

    /**
     * Returns this clock; the zone is always UTC.
     *
     * @param zone ignored
     * @return this clock
     */
    @Override
    public Clock withZone(ZoneId zone) {
        return this;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Instant instant() {
        return now;
    }
}
