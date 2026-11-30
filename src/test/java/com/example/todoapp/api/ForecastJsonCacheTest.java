package com.example.todoapp.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class ForecastJsonCacheTest {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private static final JsonNode JSON = MAPPER.createObjectNode().put("ok", true);
    private static final java.util.function.Predicate<JsonNode> VALID = JsonNode::isObject;

    @Test
    void cachesForFifteenMinutesThenRefreshes() {
        MutableClock clock = new MutableClock(Instant.parse("2026-11-30T00:00:00Z"));
        ForecastJsonCache cache = new ForecastJsonCache("test", clock);
        AtomicInteger calls = new AtomicInteger();

        ForecastFetchResult first = cache.get(() -> { calls.incrementAndGet(); return JSON; }, VALID);
        clock.advance(Duration.ofMinutes(14));
        ForecastFetchResult cached = cache.get(() -> { calls.incrementAndGet(); return JSON; }, VALID);
        assertEquals(ForecastFetchResult.State.UPDATED, first.state());
        assertEquals(ForecastFetchResult.State.FRESH_CACHE, cached.state());
        assertEquals(1, calls.get());

        clock.advance(Duration.ofMinutes(1));
        ForecastFetchResult refreshed = cache.get(() -> { calls.incrementAndGet(); return JSON; }, VALID);
        assertEquals(ForecastFetchResult.State.UPDATED, refreshed.state());
        assertEquals(2, calls.get());
    }

    @Test
    void servesStaleOnFailureAndSuppressesRetryWithoutChangingSuccessMetadata() {
        MutableClock clock = new MutableClock(Instant.parse("2026-11-30T00:00:00Z"));
        ForecastJsonCache cache = new ForecastJsonCache("test", clock);
        cache.get(() -> JSON, VALID);
        Instant successAt = clock.instant();
        Instant expiry = successAt.plus(Duration.ofMinutes(15));
        clock.advance(Duration.ofMinutes(15));

        ForecastFetchResult stale = cache.get(() -> { throw new IllegalStateException("offline"); }, VALID);
        assertSame(JSON, stale.json());
        assertTrue(stale.stale());
        assertFalse(stale.lastUpdateSucceeded());
        assertEquals(successAt, stale.lastSuccessfulAt());
        assertEquals(expiry, stale.expiresAt());

        AtomicInteger retryCalls = new AtomicInteger();
        clock.advance(Duration.ofSeconds(59));
        ForecastFetchResult suppressed = cache.get(() -> { retryCalls.incrementAndGet(); return JSON; }, VALID);
        assertEquals(ForecastFetchResult.State.RETRY_SUPPRESSED, suppressed.state());
        assertEquals(0, retryCalls.get());
        clock.advance(Duration.ofSeconds(1));
        assertEquals(ForecastFetchResult.State.UPDATED,
                cache.get(() -> { retryCalls.incrementAndGet(); return JSON; }, VALID).state());
        assertEquals(1, retryCalls.get());
    }

    @Test
    void deniesCacheAtThreeHoursAndAfterFirstFailure() {
        MutableClock clock = new MutableClock(Instant.parse("2026-11-30T00:00:00Z"));
        ForecastJsonCache neverSucceeded = new ForecastJsonCache("test", clock);
        ForecastFetchResult firstFailure = neverSucceeded.get(
                () -> { throw new IllegalStateException("offline"); }, VALID);
        assertEquals(ForecastFetchResult.State.UNAVAILABLE_NO_CACHE, firstFailure.state());
        assertNull(firstFailure.json());

        ForecastJsonCache cache = new ForecastJsonCache("test", clock);
        cache.get(() -> JSON, VALID);
        clock.advance(Duration.ofHours(3));
        ForecastFetchResult unavailable = cache.get(
                () -> { throw new IllegalStateException("offline"); }, VALID);
        assertEquals(ForecastFetchResult.State.UNAVAILABLE_EXPIRED, unavailable.state());
        assertNull(unavailable.json());
    }

    @Test
    void rejectsInvalidJsonAndKeepsTwoCacheInstancesIndependent() {
        MutableClock clock = new MutableClock(Instant.parse("2026-11-30T00:00:00Z"));
        ForecastJsonCache first = new ForecastJsonCache("first", clock);
        ForecastFetchResult invalid = first.get(() -> MAPPER.createArrayNode(), VALID);
        assertEquals(ForecastFetchResult.State.UNAVAILABLE_NO_CACHE, invalid.state());
        assertNull(invalid.json());

        ForecastJsonCache second = new ForecastJsonCache("second", clock);
        clock.advance(Duration.ofSeconds(60));
        first.get(() -> JSON, VALID);
        assertEquals(ForecastFetchResult.State.UNAVAILABLE_NO_CACHE,
                second.get(() -> { throw new IllegalStateException(); }, VALID).state());
        assertEquals(ForecastFetchResult.State.FRESH_CACHE,
                first.get(() -> { throw new AssertionError("fresh cache should skip fetch"); }, VALID).state());
    }

    @Test
    void coalescesSimultaneousRequestsForSameSource() throws Exception {
        MutableClock clock = new MutableClock(Instant.parse("2026-11-30T00:00:00Z"));
        ForecastJsonCache cache = new ForecastJsonCache("test", clock);
        AtomicInteger calls = new AtomicInteger();
        CountDownLatch enteredFetcher = new CountDownLatch(1);
        CountDownLatch releaseFetcher = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<ForecastFetchResult> first = executor.submit(() -> cache.get(() -> {
                calls.incrementAndGet();
                enteredFetcher.countDown();
                await(releaseFetcher);
                return JSON;
            }, VALID));
            assertTrue(enteredFetcher.await(5, TimeUnit.SECONDS));
            Future<ForecastFetchResult> second = executor.submit(() -> cache.get(
                    () -> { calls.incrementAndGet(); return JSON; }, VALID));
            releaseFetcher.countDown();
            assertTrue(first.get(5, TimeUnit.SECONDS).available());
            assertTrue(second.get(5, TimeUnit.SECONDS).available());
            assertEquals(1, calls.get());
        } finally {
            releaseFetcher.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void coalescesFailedSimultaneousRequestsAndSuppressesTheNextRetry() throws Exception {
        MutableClock clock = new MutableClock(Instant.parse("2026-11-30T00:00:00Z"));
        ForecastJsonCache cache = new ForecastJsonCache("test", clock);
        AtomicInteger calls = new AtomicInteger();
        CountDownLatch enteredFetcher = new CountDownLatch(1);
        CountDownLatch releaseFetcher = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<ForecastFetchResult> first = executor.submit(() -> cache.get(() -> {
                calls.incrementAndGet();
                enteredFetcher.countDown();
                await(releaseFetcher);
                throw new IllegalStateException("offline");
            }, VALID));
            assertTrue(enteredFetcher.await(5, TimeUnit.SECONDS));
            Future<ForecastFetchResult> second = executor.submit(() -> cache.get(
                    () -> { calls.incrementAndGet(); return JSON; }, VALID));
            releaseFetcher.countDown();
            assertEquals(ForecastFetchResult.State.UNAVAILABLE_NO_CACHE, first.get(5, TimeUnit.SECONDS).state());
            assertEquals(ForecastFetchResult.State.UNAVAILABLE_NO_CACHE, second.get(5, TimeUnit.SECONDS).state());
            assertEquals(1, calls.get());
            assertEquals(ForecastFetchResult.State.UNAVAILABLE_NO_CACHE,
                    cache.get(() -> { calls.incrementAndGet(); return JSON; }, VALID).state());
            assertEquals(1, calls.get());
        } finally {
            releaseFetcher.countDown();
            executor.shutdownNow();
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(5, TimeUnit.SECONDS)) throw new AssertionError("Timed out waiting for fetch release");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }

    private static final class MutableClock extends Clock {
        private Instant instant;

        private MutableClock(Instant instant) { this.instant = instant; }
        private void advance(Duration duration) { instant = instant.plus(duration); }
        @Override public ZoneId getZone() { return ZoneId.of("UTC"); }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return instant; }
    }
}
