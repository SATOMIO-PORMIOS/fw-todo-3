package com.example.todoapp.api;

import java.time.OffsetDateTime;
import com.fasterxml.jackson.annotation.JsonFormat;

/** 6時間単位の降水確率予報1件です。値が不明な場合はprobabilityをnullにします。 */
public record PrecipitationForecast(
        @JsonFormat(shape = JsonFormat.Shape.STRING) OffsetDateTime startDateTime,
        @JsonFormat(shape = JsonFormat.Shape.STRING) OffsetDateTime endDateTime,
        Integer probability) {
}
