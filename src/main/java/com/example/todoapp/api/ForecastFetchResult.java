package com.example.todoapp.api;

import java.time.Instant;
import tools.jackson.databind.JsonNode;

/** JSON本体と、そのJSONを取得したときのキャッシュ状態です。 */
public record ForecastFetchResult(
        JsonNode json,
        Instant lastSuccessfulAt,
        Instant expiresAt,
        Instant lastFailureAt,
        Instant retryAfter,
        boolean lastUpdateSucceeded,
        boolean stale,
        State state) {

    public boolean available() {
        return json != null;
    }

    public enum State {
        UPDATED,
        FRESH_CACHE,
        STALE_CACHE,
        RETRY_SUPPRESSED,
        UNAVAILABLE_NO_CACHE,
        UNAVAILABLE_EXPIRED
    }
}
