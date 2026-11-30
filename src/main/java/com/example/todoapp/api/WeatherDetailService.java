package com.example.todoapp.api;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

/** Combines parsed JMA forecasts for the current day and the following day. */
@Service
public class WeatherDetailService {

    private static final ZoneId JAPAN_ZONE = ZoneId.of("Asia/Tokyo");

    private final TimeSeriesWeatherClient timeSeriesClient;
    private final TimeSeriesWeatherParser timeSeriesParser;
    private final JmaForecastClient jmaForecastClient;
    private final PrecipitationForecastParser precipitationParser;
    private final Clock clock;

    @Autowired
    public WeatherDetailService(
            TimeSeriesWeatherClient timeSeriesClient,
            TimeSeriesWeatherParser timeSeriesParser,
            JmaForecastClient jmaForecastClient,
            PrecipitationForecastParser precipitationParser) {
        this(timeSeriesClient, timeSeriesParser, jmaForecastClient, precipitationParser, Clock.system(JAPAN_ZONE));
    }

    WeatherDetailService(
            TimeSeriesWeatherClient timeSeriesClient,
            TimeSeriesWeatherParser timeSeriesParser,
            JmaForecastClient jmaForecastClient,
            PrecipitationForecastParser precipitationParser,
            Clock clock) {
        this.timeSeriesClient = timeSeriesClient;
        this.timeSeriesParser = timeSeriesParser;
        this.jmaForecastClient = jmaForecastClient;
        this.precipitationParser = precipitationParser;
        this.clock = clock;
    }

    public WeatherDetailResponse getCurrentAndNextDay() {
        OffsetDateTime now = clock.instant().atZone(JAPAN_ZONE).toOffsetDateTime();
        LocalDate today = now.toLocalDate();
        OffsetDateTime start = today.atStartOfDay(JAPAN_ZONE).toOffsetDateTime();
        OffsetDateTime end = today.plusDays(2).atStartOfDay(JAPAN_ZONE).toOffsetDateTime();

        ParsedTimeSeries timeSeries = readTimeSeries(now, start, end);
        ParsedPrecipitation precipitation = readPrecipitation(now, start, end);

        return new WeatherDetailResponse(
                timeSeries.data() == null ? "140010" : timeSeries.data().firstAreaCode(),
                timeSeries.data() == null ? null : timeSeries.data().pointNameJP(),
                timeSeries.data() == null ? null : timeSeries.data().publishingOffice(),
                "気象庁",
                start,
                end,
                timeSeries.data() == null ? null : timeSeries.data().reportDateTime(),
                precipitation.data() == null ? null : precipitation.data().reportDateTime(),
                timeSeries.available(),
                precipitation.available(),
                timeSeries.forecasts(),
                precipitation.forecasts(),
                cacheInfo(timeSeries.fetchResult(), timeSeries.available()),
                cacheInfo(precipitation.fetchResult(), precipitation.available()));
    }

    private ParsedTimeSeries readTimeSeries(OffsetDateTime now, OffsetDateTime start, OffsetDateTime end) {
        ForecastFetchResult fetched = null;
        TimeSeriesWeatherForecast parsed = null;
        boolean available = false;
        try {
            fetched = timeSeriesClient.fetchForecastResult();
            if (fetched.available()) {
                parsed = timeSeriesParser.parse(fetched.json());
                available = !parsed.forecasts().isEmpty();
            }
        } catch (RuntimeException ignored) {
            // Keep the other forecast source usable when this source cannot be read or parsed.
        }
        List<ThreeHourlyWeatherForecast> selected = available
                ? parsed.forecasts().stream()
                        .filter(item -> includeThreeHourly(item, now, start, end))
                        .map(item -> item.dateTime().isEqual(end)
                                ? new ThreeHourlyWeatherForecast(end, null, null, item.temperature(),
                                        null, null, null, null)
                                : item)
                        .toList()
                : List.of();
        return new ParsedTimeSeries(fetched, parsed, available, selected);
    }

    private ParsedPrecipitation readPrecipitation(OffsetDateTime now, OffsetDateTime start, OffsetDateTime end) {
        ForecastFetchResult fetched = null;
        PrecipitationForecastData parsed = null;
        boolean available = false;
        try {
            fetched = jmaForecastClient.fetchForecastResult();
            if (fetched.available()) {
                parsed = precipitationParser.parse(fetched.json());
                available = !parsed.forecasts().isEmpty();
            }
        } catch (RuntimeException ignored) {
            // Keep the regional time-series forecast usable when this source cannot be read or parsed.
        }
        List<PrecipitationForecast> selected = available
                ? parsed.forecasts().stream()
                        .filter(item -> includePrecipitation(item, now, start, end))
                        .toList()
                : List.of();
        return new ParsedPrecipitation(fetched, parsed, available, selected);
    }

    private boolean includeThreeHourly(
            ThreeHourlyWeatherForecast item, OffsetDateTime now, OffsetDateTime start, OffsetDateTime end) {
        OffsetDateTime dateTime = item.dateTime();
        if (dateTime == null || dateTime.isBefore(start) || dateTime.isAfter(end)) return false;
        // The temperature at tomorrow 24:00 is tomorrow's end point and is intentionally retained.
        if (dateTime.isEqual(end)) return item.temperature() != null;

        boolean hasWeatherPeriod = item.duration() != null
                && (item.weather() != null || item.windDirection() != null || item.windSpeedLevel() != null);
        boolean activeWeatherPeriod = hasWeatherPeriod
                && dateTime.plus(item.duration()).isAfter(now)
                && dateTime.isBefore(end);
        boolean futureTemperaturePoint = item.temperature() != null && !dateTime.isBefore(now);
        return activeWeatherPeriod || futureTemperaturePoint;
    }

    private boolean includePrecipitation(
            PrecipitationForecast item, OffsetDateTime now, OffsetDateTime start, OffsetDateTime end) {
        return item.startDateTime() != null
                && item.endDateTime() != null
                && !item.startDateTime().isBefore(start)
                && item.startDateTime().isBefore(end)
                && item.endDateTime().isAfter(now);
    }

    private WeatherDetailResponse.CacheInfo cacheInfo(ForecastFetchResult result, boolean parsedAvailable) {
        if (result == null) return new WeatherDetailResponse.CacheInfo(false, null, null, false, false);
        return new WeatherDetailResponse.CacheInfo(
                parsedAvailable,
                toTokyo(result.lastSuccessfulAt()),
                toTokyo(result.lastFailureAt()),
                result.stale(),
                result.lastFailureAt() != null && !result.lastUpdateSucceeded());
    }

    private OffsetDateTime toTokyo(java.time.Instant instant) {
        return instant == null ? null : instant.atZone(JAPAN_ZONE).toOffsetDateTime();
    }

    private record ParsedTimeSeries(
            ForecastFetchResult fetchResult,
            TimeSeriesWeatherForecast data,
            boolean available,
            List<ThreeHourlyWeatherForecast> forecasts) {
    }

    private record ParsedPrecipitation(
            ForecastFetchResult fetchResult,
            PrecipitationForecastData data,
            boolean available,
            List<PrecipitationForecast> forecasts) {
    }
}
