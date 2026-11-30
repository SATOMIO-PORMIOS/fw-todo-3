package com.example.todoapp.api;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;

/** A small synchronized in-memory cache for one forecast JSON source. */
public final class ForecastJsonCache {

    static final Duration CACHE_TTL = Duration.ofMinutes(15);
    static final Duration MAX_STALE_AGE = Duration.ofHours(3);
    static final Duration RETRY_DELAY = Duration.ofSeconds(60);

    private static final Logger logger = LoggerFactory.getLogger(ForecastJsonCache.class);

    private final String sourceName;
    private final Clock clock;
    private Entry entry;
    private Instant lastFailureAt;
    private Instant retryAfter;
    private boolean lastUpdateSucceeded;

    public ForecastJsonCache(String sourceName) {
        this(sourceName, Clock.systemUTC());
    }

    ForecastJsonCache(String sourceName, Clock clock) {
        this.sourceName = sourceName;
        this.clock = clock;
    }

    /** Checks freshness, performs at most one update at a time, and returns JSON with its state. */
    public synchronized ForecastFetchResult get(
            Supplier<JsonNode> fetch, Predicate<JsonNode> validJson) {
        Instant now = clock.instant();
        if (entry != null && now.isBefore(entry.expiresAt())) {
            return result(ForecastFetchResult.State.FRESH_CACHE, false);
        }
        if (retryAfter != null && now.isBefore(retryAfter)) {
            return unavailableOrStale(ForecastFetchResult.State.RETRY_SUPPRESSED, now);
        }

        try {
            JsonNode json = fetch.get();
            if (json == null || !validJson.test(json)) {
                throw new IllegalStateException("取得したJSONが空、または想定した形式ではありません。");
            }
            now = clock.instant();
            entry = new Entry(json, now, now.plus(CACHE_TTL));
            lastFailureAt = null;
            retryAfter = null;
            lastUpdateSucceeded = true;
            logger.info("{}の予報JSONを取得し、キャッシュを更新しました。", sourceName);
            return result(ForecastFetchResult.State.UPDATED, false);
        } catch (RuntimeException exception) {
            now = clock.instant();
            lastFailureAt = now;
            retryAfter = now.plus(RETRY_DELAY);
            lastUpdateSucceeded = false;
            logger.warn("{}の予報JSON取得に失敗しました。60秒間再取得を抑制します。", sourceName, exception);
            return unavailableOrStale(ForecastFetchResult.State.STALE_CACHE, now);
        }
    }

    private ForecastFetchResult unavailableOrStale(ForecastFetchResult.State requestedState, Instant now) {
        if (entry != null && now.isBefore(entry.successAt().plus(MAX_STALE_AGE))) {
            if (requestedState == ForecastFetchResult.State.STALE_CACHE) {
                logger.info("{}の取得失敗後、古いキャッシュを利用します。", sourceName);
                return result(ForecastFetchResult.State.STALE_CACHE, true);
            }
            return result(requestedState, true);
        }
        ForecastFetchResult.State state = entry == null
                ? ForecastFetchResult.State.UNAVAILABLE_NO_CACHE
                : ForecastFetchResult.State.UNAVAILABLE_EXPIRED;
        if (requestedState == ForecastFetchResult.State.RETRY_SUPPRESSED) {
            logger.debug("{}は再試行抑制中で、利用可能なキャッシュがありません。", sourceName);
        } else if (entry != null) {
            logger.warn("{}のキャッシュが利用上限の3時間を超えました。", sourceName);
        }
        return result(state, false);
    }

    private ForecastFetchResult result(ForecastFetchResult.State state, boolean stale) {
        boolean usable = state != ForecastFetchResult.State.UNAVAILABLE_NO_CACHE
                && state != ForecastFetchResult.State.UNAVAILABLE_EXPIRED;
        return new ForecastFetchResult(
                usable && entry != null ? entry.json() : null,
                entry == null ? null : entry.successAt(),
                entry == null ? null : entry.expiresAt(),
                lastFailureAt,
                retryAfter,
                lastUpdateSucceeded,
                stale,
                state);
    }

    private record Entry(JsonNode json, Instant successAt, Instant expiresAt) {}
}
