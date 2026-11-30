package com.example.todoapp.api;

import java.time.OffsetDateTime;

/** 6時間単位の降水確率予報1件です。値が不明な場合はprobabilityをnullにします。 */
public record PrecipitationForecast(
        OffsetDateTime startDateTime,
        OffsetDateTime endDateTime,
        Integer probability) {
}
