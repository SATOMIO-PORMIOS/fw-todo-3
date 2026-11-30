package com.example.todoapp.api;

import java.time.Duration;
import java.time.OffsetDateTime;
import com.fasterxml.jackson.annotation.JsonFormat;

/** 3時間刻みの予報1件です。欠けている値はnullで保持します。 */
public record ThreeHourlyWeatherForecast(
        @JsonFormat(shape = JsonFormat.Shape.STRING) OffsetDateTime dateTime,
        @JsonFormat(shape = JsonFormat.Shape.STRING) Duration duration,
        String weather,
        Integer temperature,
        String windDirection,
        Integer windSpeedLevel,
        Integer windSpeedMin,
        Integer windSpeedMax) {
}
