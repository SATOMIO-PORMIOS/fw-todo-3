package com.example.todoapp.mcp;

import com.example.todoapp.api.PrecipitationForecast;
import com.example.todoapp.api.ThreeHourlyWeatherForecast;
import com.example.todoapp.api.WeatherDetailResponse;
import com.example.todoapp.api.WeatherDetailService;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.List;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class WeatherTools {

    private static final ZoneId JAPAN_ZONE = ZoneId.of("Asia/Tokyo");
    private static final String AREA_CODE = "140010";
    private final WeatherDetailService weatherDetailService;
    private final Clock clock;

    @Autowired
    public WeatherTools(WeatherDetailService weatherDetailService) {
        this(weatherDetailService, Clock.system(JAPAN_ZONE));
    }

    WeatherTools(WeatherDetailService weatherDetailService, Clock clock) {
        this.weatherDetailService = weatherDetailService;
        this.clock = clock;
    }

    @McpTool(
            name = "get_weather_forecast",
            description = "横浜の今日または明日の詳細天気予報を取得する。天気、気温、風向、最大風速、降水確率を返す。今日または明日のTodoの予定を確認する場合にも利用できる。")
    public WeatherForecastToolResponse getWeatherForecast(
            @McpToolParam(description = "対象日（yyyy-MM-dd、省略時は今日）", required = false) String date) {
        LocalDate today = clock.instant().atZone(JAPAN_ZONE).toLocalDate();
        LocalDate targetDate;
        try {
            if (date == null || date.isBlank()) {
                targetDate = today;
            } else if (!date.matches("\\d{4}-\\d{2}-\\d{2}")) {
                return notRequested("invalid_date", "日付は yyyy-MM-dd 形式で指定してください。", null);
            } else {
                targetDate = LocalDate.parse(date);
            }
        } catch (DateTimeParseException exception) {
            return notRequested("invalid_date", "日付は yyyy-MM-dd 形式で指定してください。", null);
        }

        if (!targetDate.equals(today) && !targetDate.equals(today.plusDays(1))) {
            return notRequested("unsupported_date", "取得できるのは今日または明日の予報です。", targetDate);
        }

        try {
            WeatherDetailResponse response = weatherDetailService.getCurrentAndNextDay();
            return fromResponse(response, targetDate, today);
        } catch (RuntimeException exception) {
            return unavailable(targetDate, "天気予報を取得できませんでした。Todoの確認は引き続き利用できます。");
        }
    }

    private WeatherForecastToolResponse fromResponse(
            WeatherDetailResponse response, LocalDate targetDate, LocalDate today) {
        OffsetDateTime now = clock.instant().atZone(JAPAN_ZONE).toOffsetDateTime();
        OffsetDateTime dayStart = targetDate.atStartOfDay(JAPAN_ZONE).toOffsetDateTime();
        OffsetDateTime dayEnd = targetDate.plusDays(1).atStartOfDay(JAPAN_ZONE).toOffsetDateTime();
        List<WeatherForecastToolResponse.ThreeHourlyEntry> threeHourly = response.threeHourlyForecasts().stream()
                .filter(item -> belongsToTargetDay(item, targetDate, dayEnd))
                .map(item -> toThreeHourlyEntry(item, dayEnd))
                .toList();
        List<PrecipitationForecast> precipitation = response.precipitationForecasts().stream()
                .filter(item -> overlapsTargetDay(item, dayStart, dayEnd, now))
                .toList();

        boolean anyAvailable = response.timeSeriesAvailable() || response.precipitationAvailable();
        String status = response.timeSeriesAvailable()
                ? (response.precipitationAvailable() ? "success" : "partial")
                : (response.precipitationAvailable() ? "partial" : "unavailable");
        String message = anyAvailable ? "指定日の予報を返します。" : "指定日の予報を取得できませんでした。";

        return new WeatherForecastToolResponse(
                status,
                message,
                targetDate,
                response.areaCode(),
                response.pointName(),
                response.publishingOffice(),
                response.informationSource(),
                response.timeSeriesReportDateTime(),
                response.precipitationReportDateTime(),
                response.timeSeriesAvailable(),
                response.precipitationAvailable(),
                sourceStatus(response.timeSeriesCache()),
                sourceStatus(response.precipitationCache()),
                threeHourly,
                precipitation);
    }

    private boolean belongsToTargetDay(
            ThreeHourlyWeatherForecast forecast, LocalDate targetDate, OffsetDateTime dayEnd) {
        if (forecast.dateTime() == null) return false;
        OffsetDateTime dateTime = forecast.dateTime().atZoneSameInstant(JAPAN_ZONE).toOffsetDateTime();
        if (dateTime.isEqual(dayEnd)) return forecast.temperature() != null;
        return dateTime.toLocalDate().equals(targetDate);
    }

    private WeatherForecastToolResponse.ThreeHourlyEntry toThreeHourlyEntry(
            ThreeHourlyWeatherForecast forecast, OffsetDateTime dayEnd) {
        boolean dayEndTemperature = forecast.dateTime().isEqual(dayEnd);
        return new WeatherForecastToolResponse.ThreeHourlyEntry(
                forecast.dateTime(),
                dayEndTemperature ? null : forecast.duration(),
                dayEndTemperature ? null : forecast.weather(),
                forecast.temperature(),
                dayEndTemperature ? null : forecast.windDirection(),
                dayEndTemperature ? null : forecast.windSpeedLevel(),
                dayEndTemperature ? null : forecast.windSpeedMin(),
                dayEndTemperature ? null : forecast.windSpeedMax(),
                dayEndTemperature);
    }

    private boolean overlapsTargetDay(
            PrecipitationForecast forecast,
            OffsetDateTime dayStart,
            OffsetDateTime dayEnd,
            OffsetDateTime now) {
        return forecast.startDateTime() != null
                && forecast.endDateTime() != null
                && forecast.startDateTime().isBefore(dayEnd)
                && forecast.endDateTime().isAfter(dayStart)
                && forecast.endDateTime().isAfter(now);
    }

    private WeatherForecastToolResponse.SourceStatus sourceStatus(WeatherDetailResponse.CacheInfo cache) {
        if (cache == null) return new WeatherForecastToolResponse.SourceStatus(true, false, null, null, false, false);
        return new WeatherForecastToolResponse.SourceStatus(
                true,
                cache.available(),
                cache.lastSuccessfulAt(),
                cache.lastFailureAt(),
                cache.stale(),
                cache.updateFailed());
    }

    private WeatherForecastToolResponse notRequested(String status, String message, LocalDate targetDate) {
        WeatherForecastToolResponse.SourceStatus notRequested =
                new WeatherForecastToolResponse.SourceStatus(false, false, null, null, false, false);
        return new WeatherForecastToolResponse(status, message, targetDate, AREA_CODE, null, null, "気象庁",
                null, null, false, false, notRequested, notRequested, List.of(), List.of());
    }

    private WeatherForecastToolResponse unavailable(LocalDate targetDate, String message) {
        WeatherForecastToolResponse.SourceStatus unavailable =
                new WeatherForecastToolResponse.SourceStatus(true, false, null, null, false, true);
        return new WeatherForecastToolResponse("unavailable", message, targetDate, AREA_CODE, null, null,
                "気象庁", null, null, false, false, unavailable, unavailable, List.of(), List.of());
    }
}
