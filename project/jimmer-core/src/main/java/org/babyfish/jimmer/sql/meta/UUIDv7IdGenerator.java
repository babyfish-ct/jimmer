package org.babyfish.jimmer.sql.meta;

import java.security.SecureRandom;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Generates time-ordered UUIDs (RFC 9562, version 7).
 *
 * <p>New ids are appended to the end of the primary key index, instead of being
 * spread over all of it as the random ids of {@link UUIDIdGenerator} are.</p>
 *
 * <p>Within one JVM the ids are strictly increasing, also those of the same
 * millisecond: the 12 bits after the version are a counter
 * (RFC 9562, section 6.2, method 1). The order is the one of the 128 bits
 * read as an unsigned number, which is also the order of the text.</p>
 *
 * <p>An id tells when it was created. Use {@link UUIDIdGenerator} if that must
 * not be visible.</p>
 */
public class UUIDv7IdGenerator implements UserIdGenerator<UUID> {

    private static final int COUNTER_BITS = 12;

    private static final SecureRandom RANDOM = new SecureRandom();

    /** The milliseconds and the counter of the last id, shared by all instances. */
    private static final AtomicLong LAST = new AtomicLong();

    @Override
    public UUID generate(Class<?> entityType) {
        return next(System.currentTimeMillis());
    }

    static UUID next(long millis) {
        // Starts in the lower half of the counter, at least 2048 more ids fit into the same millisecond.
        long first = millis << COUNTER_BITS | RANDOM.nextInt(1 << (COUNTER_BITS - 1));
        // If the counter overflows or the clock goes back, the ids go on from the last one, a bit ahead of the clock.
        long tick = LAST.updateAndGet(last -> last >>> COUNTER_BITS < millis ? first : last + 1);
        long mostSigBits = (tick >>> COUNTER_BITS) << 16 | 0x7000L | (tick & 0xFFFL);
        long leastSigBits = RANDOM.nextLong() >>> 2 | 0x8000000000000000L;
        return new UUID(mostSigBits, leastSigBits);
    }
}
