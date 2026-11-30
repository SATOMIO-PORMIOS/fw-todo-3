package com.example.todoapp.api;

import java.time.Duration;
import java.time.OffsetDateTime;

/** 3時間刻みの予報1件です。欠けている値はnullで保持します。 */
public record ThreeHourlyWeatherForecast(
        OffsetDateTime dateTime,
        Duration duration,
        String weather,
        Integer temperature,
        String windDirection,
        Integer windSpeedLevel,
        Integer windSpeedMin,
        Integer windSpeedMax) {
}
