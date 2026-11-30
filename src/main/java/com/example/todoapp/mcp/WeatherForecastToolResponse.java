package com.example.todoapp.mcp;

import com.example.todoapp.api.PrecipitationForecast;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/** Structured MCP result for one Tokyo calendar date. */
public record WeatherForecastToolResponse(
        String status,
        String message,
        LocalDate targetDate,
        String areaCode,
        String pointName,
        String publishingOffice,
        String informationSource,
        OffsetDateTime timeSeriesReportDateTime,
        OffsetDateTime precipitationReportDateTime,
        boolean timeSeriesAvailable,
        boolean precipitationAvailable,
        SourceStatus timeSeriesStatus,
        SourceStatus precipitationStatus,
        List<ThreeHourlyEntry> threeHourlyForecasts,
        List<PrecipitationForecast> precipitationForecasts) {

    public WeatherForecastToolResponse {
        threeHourlyForecasts = List.copyOf(threeHourlyForecasts);
        precipitationForecasts = List.copyOf(precipitationForecasts);
    }

    public record SourceStatus(
            boolean requested,
            boolean available,
            OffsetDateTime lastSuccessfulAt,
            OffsetDateTime lastFailureAt,
            boolean stale,
            boolean updateFailed) {
    }

    /** targetDayEndTemperature marks next-day 00:00, which is the target date's 24:00 temperature point. */
    public record ThreeHourlyEntry(
            OffsetDateTime dateTime,
            Duration duration,
            String weather,
            Integer temperature,
            String windDirection,
            Integer windSpeedLevel,
            Integer windSpeedMin,
            Integer windSpeedMax,
            boolean targetDayEndTemperature) {
    }
}
