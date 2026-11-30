package com.example.todoapp.api;

import java.time.OffsetDateTime;
import java.util.List;

/** 発表日時、対象地域、日時順の降水確率一覧を保持します。 */
public record PrecipitationForecastData(
        String areaCode,
        OffsetDateTime reportDateTime,
        List<PrecipitationForecast> forecasts) {

    public PrecipitationForecastData {
        forecasts = List.copyOf(forecasts);
    }
}
