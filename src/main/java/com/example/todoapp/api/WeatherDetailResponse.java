package com.example.todoapp.api;

import java.time.OffsetDateTime;
import java.util.List;
import com.fasterxml.jackson.annotation.JsonFormat;

/** Detailed weather forecasts and independent source/cache status for the requested period. */
public record WeatherDetailResponse(
        String areaCode,
        String pointName,
        String publishingOffice,
        String informationSource,
        @JsonFormat(shape = JsonFormat.Shape.STRING) OffsetDateTime periodStart,
        @JsonFormat(shape = JsonFormat.Shape.STRING) OffsetDateTime periodEnd,
        @JsonFormat(shape = JsonFormat.Shape.STRING) OffsetDateTime timeSeriesReportDateTime,
        @JsonFormat(shape = JsonFormat.Shape.STRING) OffsetDateTime precipitationReportDateTime,
        boolean timeSeriesAvailable,
        boolean precipitationAvailable,
        List<ThreeHourlyWeatherForecast> threeHourlyForecasts,
        List<PrecipitationForecast> precipitationForecasts,
        CacheInfo timeSeriesCache,
        CacheInfo precipitationCache) {

    public WeatherDetailResponse {
        threeHourlyForecasts = List.copyOf(threeHourlyForecasts);
        precipitationForecasts = List.copyOf(precipitationForecasts);
    }

    /** Retrieval timestamps are application times, separate from the JMA report times above. */
    public record CacheInfo(
            boolean available,
            @JsonFormat(shape = JsonFormat.Shape.STRING) OffsetDateTime lastSuccessfulAt,
            @JsonFormat(shape = JsonFormat.Shape.STRING) OffsetDateTime lastFailureAt,
            boolean stale,
            boolean updateFailed) {
    }
}
