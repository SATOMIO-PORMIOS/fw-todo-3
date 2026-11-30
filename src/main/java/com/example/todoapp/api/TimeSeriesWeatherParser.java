package com.example.todoapp.api;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/** 地域時系列予報JSONを読み取り、日時を基準に1本の時系列へまとめます。 */
@Component
public class TimeSeriesWeatherParser {

    private static final ZoneId JAPAN_ZONE = ZoneId.of("Asia/Tokyo");

    public TimeSeriesWeatherForecast parse(JsonNode source) {
        if (source == null || !source.isObject()) {
            throw new IllegalArgumentException("地域時系列予報JSONはオブジェクトである必要があります。");
        }

        JsonNode areaSeries = source.path("areaTimeSeries");
        JsonNode pointSeries = source.path("pointTimeSeries");
        Map<OffsetDateTime, ForecastBuilder> forecasts = new TreeMap<>();

        JsonNode areaTimes = areaSeries.path("timeDefines");
        JsonNode weatherValues = areaSeries.path("weather");
        JsonNode windValues = areaSeries.path("wind");
        if (areaTimes.isArray()) {
            for (int i = 0; i < areaTimes.size(); i++) {
                JsonNode time = areaTimes.path(i);
                OffsetDateTime dateTime = parseDateTime(time.path("dateTime").asText());
                if (dateTime == null) continue;

                ForecastBuilder forecast = forecasts.computeIfAbsent(dateTime, ForecastBuilder::new);
                forecast.duration = parseDuration(time.path("duration").asText());
                forecast.weather = textOrNull(weatherValues.path(i));
                parseWind(windValues.path(i), forecast);
            }
        }

        JsonNode pointTimes = pointSeries.path("timeDefines");
        JsonNode temperatures = pointSeries.path("temperature");
        if (pointTimes.isArray()) {
            for (int i = 0; i < pointTimes.size(); i++) {
                OffsetDateTime dateTime = parseDateTime(pointTimes.path(i).path("dateTime").asText());
                if (dateTime == null) continue;
                ForecastBuilder forecast = forecasts.computeIfAbsent(dateTime, ForecastBuilder::new);
                forecast.temperature = integerOrNull(temperatures.path(i));
            }
        }

        return new TimeSeriesWeatherForecast(
                textOrNull(source.path("firstAreaCode")),
                textOrNull(source.path("publishingOffice")),
                parseDateTime(source.path("reportDateTime").asText()),
                textOrNull(pointSeries.path("pointNameJP")),
                forecasts.values().stream().map(ForecastBuilder::build).toList());
    }

    private void parseWind(JsonNode wind, ForecastBuilder forecast) {
        if (wind == null || !wind.isObject()) return;
        forecast.windDirection = textOrNull(wind.path("direction"));
        forecast.windSpeedLevel = integerOrNull(wind.path("speed"));

        String range = textOrNull(wind.path("range"));
        if (range == null) return;
        String[] bounds = range.trim().split("\\s+");
        if (bounds.length != 2) return;

        Integer minimum = parseBound(bounds[0]);
        Integer maximum = "INF".equalsIgnoreCase(bounds[1]) ? null : parseBound(bounds[1]);
        if (minimum == null || (!"INF".equalsIgnoreCase(bounds[1]) && maximum == null)) return;
        if (maximum != null && maximum < minimum) return;

        forecast.windSpeedMin = minimum;
        forecast.windSpeedMax = maximum;
    }

    private Integer parseBound(String value) {
        try {
            int bound = Integer.parseInt(value);
            return bound < 0 ? null : bound;
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private Integer integerOrNull(JsonNode value) {
        if (value == null || !value.isNumber()) return null;
        String text = value.asText();
        try {
            return Integer.valueOf(text);
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private String textOrNull(JsonNode value) {
        if (value == null || value.isMissingNode() || value.isNull()) return null;
        String text = value.asText();
        return text == null || text.isBlank() ? null : text;
    }

    private OffsetDateTime parseDateTime(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return OffsetDateTime.parse(value).atZoneSameInstant(JAPAN_ZONE).toOffsetDateTime();
        } catch (DateTimeParseException exception) {
            return null;
        }
    }

    private Duration parseDuration(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return Duration.parse(value);
        } catch (DateTimeParseException exception) {
            return null;
        }
    }

    private static class ForecastBuilder {
        private final OffsetDateTime dateTime;
        private Duration duration;
        private String weather;
        private Integer temperature;
        private String windDirection;
        private Integer windSpeedLevel;
        private Integer windSpeedMin;
        private Integer windSpeedMax;

        private ForecastBuilder(OffsetDateTime dateTime) {
            this.dateTime = dateTime;
        }

        private ThreeHourlyWeatherForecast build() {
            return new ThreeHourlyWeatherForecast(dateTime, duration, weather, temperature,
                    windDirection, windSpeedLevel, windSpeedMin, windSpeedMax);
        }
    }
}
