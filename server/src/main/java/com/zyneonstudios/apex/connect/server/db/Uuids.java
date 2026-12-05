package com.zyneonstudios.apex.connect.server.db;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Generates time-ordered UUIDs (version 7, RFC 9562) in the application, for ids that are not
 * created by the database.
 */
public final class Uuids {

    /**
     * Prevents instantiation of this utility class.
     */
    private Uuids() {
    }

    /**
     * Creates a version 7 UUID for the given time.
     *
     * @param time the timestamp encoded in the first 48 bits
     * @return the UUID
     */
    public static UUID v7(Instant time) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        long millis = time.toEpochMilli() & 0xFFFF_FFFF_FFFFL;
        long most = (millis << 16) | 0x7000L | (random.nextLong() & 0x0FFFL);
        long least = (random.nextLong() & 0x3FFF_FFFF_FFFF_FFFFL) | 0x8000_0000_0000_0000L;
        return new UUID(most, least);
    }
}
