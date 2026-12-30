package org.babyfish.jimmer.sql.meta;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public class UUIDv7IdGeneratorTest {

    @Test
    public void testLayout() {
        long before = System.currentTimeMillis();
        UUID id = new UUIDv7IdGenerator().generate(Object.class);
        Assertions.assertEquals(7, id.version());
        Assertions.assertEquals(2, id.variant());
        // Other tests of this class may have moved the last id ahead of the clock, never behind it.
        Assertions.assertTrue(millis(id) >= before);
    }

    @Test
    public void testIncreasingWithinOneMillisecond() {
        long millis = unusedMillis();
        UUID last = UUIDv7IdGenerator.next(millis);
        Assertions.assertEquals(millis, millis(last));
        // More ids than the 12 bits of the counter can tell apart.
        for (int i = 0; i < 10_000; i++) {
            UUID id = UUIDv7IdGenerator.next(millis);
            assertIncreasing(last, id);
            Assertions.assertEquals(7, id.version());
            last = id;
        }
    }

    @Test
    public void testIncreasingWhenClockGoesBack() {
        long millis = unusedMillis();
        UUID last = UUIDv7IdGenerator.next(millis);
        assertIncreasing(last, UUIDv7IdGenerator.next(millis - 500));
    }

    @Test
    public void testConcurrent() throws Exception {
        int threads = 8;
        int count = 20_000;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        try {
            List<Future<List<UUID>>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                // An instance per thread, as each entity type may have its own.
                UUIDv7IdGenerator generator = new UUIDv7IdGenerator();
                futures.add(executor.submit(() -> {
                    List<UUID> ids = new ArrayList<>(count);
                    for (int ii = 0; ii < count; ii++) {
                        ids.add(generator.generate(Object.class));
                    }
                    return ids;
                }));
            }
            Set<Long> ticks = new HashSet<>();
            for (Future<List<UUID>> future : futures) {
                List<UUID> ids = future.get();
                for (int i = 1; i < count; i++) {
                    assertIncreasing(ids.get(i - 1), ids.get(i));
                }
                for (UUID id : ids) {
                    ticks.add(id.getMostSignificantBits());
                }
            }
            Assertions.assertEquals(threads * count, ticks.size());
        } finally {
            executor.shutdownNow();
        }
    }

    /** The last id is shared, so a test of one millisecond takes one that no id was generated in. */
    private static long unusedMillis() {
        return millis(UUIDv7IdGenerator.next(System.currentTimeMillis())) + 1_000;
    }

    private static long millis(UUID id) {
        return id.getMostSignificantBits() >>> 16;
    }

    private static void assertIncreasing(UUID previous, UUID next) {
        Assertions.assertTrue(
                previous.toString().compareTo(next.toString()) < 0,
                () -> previous + " should be less than " + next
        );
    }
}
