package com.example.todoapp.mcp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.todoapp.api.PrecipitationForecast;
import com.example.todoapp.api.ThreeHourlyWeatherForecast;
import com.example.todoapp.api.WeatherDetailResponse;
import com.example.todoapp.api.WeatherDetailService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;

class WeatherToolsTest {

    private static final ZoneId TOKYO = ZoneId.of("Asia/Tokyo");
    private static final Clock NOVEMBER_CLOCK = Clock.fixed(Instant.parse("2026-11-30T01:30:00Z"), ZoneId.of("UTC"));

    @Test
    void declaresTheExpectedOptionalMcpTool() throws Exception {
        var method = WeatherTools.class.getMethod("getWeatherForecast", String.class);
        McpTool tool = method.getAnnotation(McpTool.class);
        McpToolParam parameter = method.getParameters()[0].getAnnotation(McpToolParam.class);

        assertEquals("get_weather_forecast", tool.name());
        assertFalse(parameter.required());
    }

    @Test
    void returnsTodaysRemainingForecastByDefaultAndKeepsEndTemperatureSeparate() {
        StubWeatherDetailService service = new StubWeatherDetailService(response(true, true, true));
        WeatherForecastToolResponse result = tools(service, NOVEMBER_CLOCK).getWeatherForecast(null);

        assertEquals("success", result.status());
        assertEquals(LocalDate.parse("2026-11-30"), result.targetDate());
        assertEquals(4, result.threeHourlyForecasts().size());
        assertEquals("2026-11-30T09:00+09:00", result.threeHourlyForecasts().getFirst().dateTime().toString());
        assertEquals(0, result.threeHourlyForecasts().getFirst().temperature());
        assertEquals(6, result.threeHourlyForecasts().get(1).windSpeedLevel());
        assertEquals(20, result.threeHourlyForecasts().get(1).windSpeedMin());
        assertNull(result.threeHourlyForecasts().get(1).windSpeedMax());
        WeatherForecastToolResponse.ThreeHourlyEntry dayEnd = result.threeHourlyForecasts().getLast();
        assertEquals("2026-12-01T00:00+09:00", dayEnd.dateTime().toString());
        assertTrue(dayEnd.targetDayEndTemperature());
        assertEquals(4, dayEnd.temperature());
        assertNull(dayEnd.weather());
        assertNull(dayEnd.windDirection());
        assertNull(dayEnd.duration());
        assertEquals(3, result.precipitationForecasts().size());
        assertEquals(0, result.precipitationForecasts().getFirst().probability());
        assertNull(result.precipitationForecasts().get(1).probability());
        assertFalse(result.threeHourlyForecasts().stream()
                .anyMatch(item -> item.weather() != null && item.weather().equals("tomorrow weather")));
        assertTrue(result.timeSeriesStatus().stale());
        assertTrue(result.timeSeriesStatus().updateFailed());
        assertEquals("2026-11-30T10:10+09:00", result.timeSeriesStatus().lastSuccessfulAt().toString());
        assertEquals("2026-11-30T10:29+09:00", result.timeSeriesStatus().lastFailureAt().toString());
        assertEquals(1, service.calls);
    }

    @Test
    void preservesSuccessfulCacheStateAndTimestamps() {
        WeatherForecastToolResponse result = tools(
                new StubWeatherDetailService(response(true, true, false)), NOVEMBER_CLOCK)
                .getWeatherForecast(null);

        assertFalse(result.timeSeriesStatus().stale());
        assertFalse(result.timeSeriesStatus().updateFailed());
        assertEquals("2026-11-30T10:10+09:00", result.timeSeriesStatus().lastSuccessfulAt().toString());
        assertNull(result.timeSeriesStatus().lastFailureAt());
    }

    @Test
    void returnsOnlyTomorrowForecastsAndTomorrowEndTemperature() {
        WeatherForecastToolResponse result = tools(new StubWeatherDetailService(response(true, true, false)), NOVEMBER_CLOCK)
                .getWeatherForecast("2026-12-01");

        assertEquals(LocalDate.parse("2026-12-01"), result.targetDate());
        assertEquals(4, result.threeHourlyForecasts().size());
        assertTrue(result.threeHourlyForecasts().stream()
                .allMatch(item -> item.dateTime().toLocalDate().equals(LocalDate.parse("2026-12-01"))
                        || item.targetDayEndTemperature()));
        assertEquals("2026-12-02T00:00+09:00", result.threeHourlyForecasts().getLast().dateTime().toString());
        assertTrue(result.threeHourlyForecasts().getLast().targetDayEndTemperature());
        assertEquals(2, result.precipitationForecasts().size());
        assertEquals(60, result.precipitationForecasts().getLast().probability());
    }

    @Test
    void rejectsInvalidOrUnsupportedDatesWithoutCallingService() {
        StubWeatherDetailService service = new StubWeatherDetailService(response(true, true, false));
        WeatherTools tools = tools(service, NOVEMBER_CLOCK);

        WeatherForecastToolResponse malformed = tools.getWeatherForecast("2026-2-01");
        assertEquals("invalid_date", malformed.status());
        assertFalse(malformed.timeSeriesStatus().requested());
        assertEquals("unsupported_date", tools.getWeatherForecast("2026-12-02").status());
        assertEquals(0, service.calls);
    }

    @Test
    void basesCurrentDateAndYearRolloverOnTokyoTime() {
        Clock justAfterTokyoNewYear = Clock.fixed(Instant.parse("2026-12-31T15:00:00Z"), ZoneId.of("UTC"));
        StubWeatherDetailService service = new StubWeatherDetailService(response(true, true, false));
        WeatherTools tools = tools(service, justAfterTokyoNewYear);

        assertEquals(LocalDate.parse("2027-01-01"), tools.getWeatherForecast(null).targetDate());
        assertEquals("unsupported_date", tools.getWeatherForecast("2026-12-31").status());
        assertEquals(LocalDate.parse("2027-01-02"), tools.getWeatherForecast("2027-01-02").targetDate());
        assertEquals(2, service.calls);
    }

    @Test
    void preservesIndependentPartialAndUnavailableStates() {
        WeatherForecastToolResponse partial = tools(
                new StubWeatherDetailService(response(true, false, false)), NOVEMBER_CLOCK).getWeatherForecast(null);
        assertEquals("partial", partial.status());
        assertTrue(partial.timeSeriesAvailable());
        assertFalse(partial.precipitationAvailable());
        assertTrue(partial.precipitationForecasts().isEmpty());

        WeatherForecastToolResponse precipitationOnly = tools(
                new StubWeatherDetailService(response(false, true, false)), NOVEMBER_CLOCK).getWeatherForecast(null);
        assertEquals("partial", precipitationOnly.status());
        assertFalse(precipitationOnly.timeSeriesAvailable());
        assertTrue(precipitationOnly.precipitationAvailable());
        assertTrue(precipitationOnly.threeHourlyForecasts().isEmpty());
        assertFalse(precipitationOnly.precipitationForecasts().isEmpty());

        WeatherForecastToolResponse unavailable = tools(
                new StubWeatherDetailService(response(false, false, false)), NOVEMBER_CLOCK).getWeatherForecast(null);
        assertEquals("unavailable", unavailable.status());
        assertFalse(unavailable.timeSeriesAvailable());
        assertFalse(unavailable.precipitationAvailable());
        assertTrue(unavailable.threeHourlyForecasts().isEmpty());
        assertTrue(unavailable.precipitationForecasts().isEmpty());
    }

    @Test
    void marksServiceFailureWithoutThrowingFromTheMcpTool() {
        StubWeatherDetailService service = new StubWeatherDetailService(null) {
            @Override public WeatherDetailResponse getCurrentAndNextDay() {
                calls++;
                throw new IllegalStateException("forecast unavailable");
            }
        };
        WeatherForecastToolResponse result = tools(service, NOVEMBER_CLOCK).getWeatherForecast(null);
        assertEquals("unavailable", result.status());
        assertTrue(result.timeSeriesStatus().updateFailed());
        assertTrue(result.precipitationStatus().updateFailed());
    }

    private WeatherTools tools(WeatherDetailService service, Clock clock) {
        return new WeatherTools(service, clock);
    }

    private static WeatherDetailResponse response(boolean timeAvailable, boolean rainAvailable, boolean fail) {
        List<ThreeHourlyWeatherForecast> times = List.of(
                forecast("2026-11-30T09:00:00+09:00", Duration.ofHours(3), "晴れ", 0, "南", 2, 3, 5),
                forecast("2026-11-30T15:00:00+09:00", Duration.ofHours(3), "雨", 2, "南西", 6, 20, null),
                forecast("2026-11-30T21:00:00+09:00", Duration.ofHours(3), "雪", -2, "西", 4, 10, 14),
                forecast("2026-12-01T00:00:00+09:00", Duration.ofHours(3), "tomorrow weather", 4, "北", 3, 6, 9),
                forecast("2026-12-01T09:00:00+09:00", Duration.ofHours(3), "くもり", 6, "北東", 2, 3, 5),
                forecast("2026-12-01T21:00:00+09:00", Duration.ofHours(3), "雨", 1, "東", 1, 0, 2),
                forecast("2026-12-02T00:00:00+09:00", null, null, 14, null, null, null, null));
        List<PrecipitationForecast> rain = List.of(
                precipitation("2026-11-30T06:00:00+09:00", "2026-11-30T12:00:00+09:00", 0),
                precipitation("2026-11-30T12:00:00+09:00", "2026-11-30T18:00:00+09:00", null),
                precipitation("2026-11-30T18:00:00+09:00", "2026-12-01T00:00:00+09:00", 30),
                precipitation("2026-12-01T00:00:00+09:00", "2026-12-01T06:00:00+09:00", 40),
                precipitation("2026-12-01T18:00:00+09:00", "2026-12-02T00:00:00+09:00", 60),
                precipitation("2026-12-02T00:00:00+09:00", "2026-12-02T06:00:00+09:00", 70));
        OffsetDateTime success = OffsetDateTime.parse("2026-11-30T10:10:00+09:00");
        OffsetDateTime failure = OffsetDateTime.parse("2026-11-30T10:29:00+09:00");
        WeatherDetailResponse.CacheInfo timeCache = new WeatherDetailResponse.CacheInfo(
                timeAvailable, success, fail ? failure : null, fail, fail);
        WeatherDetailResponse.CacheInfo rainCache = new WeatherDetailResponse.CacheInfo(
                rainAvailable, success, null, false, false);
        return new WeatherDetailResponse("140010", "横浜", "横浜地方気象台", "気象庁",
                OffsetDateTime.parse("2026-11-30T00:00:00+09:00"),
                OffsetDateTime.parse("2026-12-02T00:00:00+09:00"),
                OffsetDateTime.parse("2026-11-30T11:00:00+09:00"),
                OffsetDateTime.parse("2026-11-30T11:05:00+09:00"),
                timeAvailable, rainAvailable,
                timeAvailable ? times : List.of(), rainAvailable ? rain : List.of(), timeCache, rainCache);
    }

    private static ThreeHourlyWeatherForecast forecast(
            String at, Duration duration, String weather, Integer temperature,
            String direction, Integer level, Integer min, Integer max) {
        return new ThreeHourlyWeatherForecast(OffsetDateTime.parse(at), duration, weather, temperature,
                direction, level, min, max);
    }

    private static PrecipitationForecast precipitation(String from, String to, Integer probability) {
        return new PrecipitationForecast(OffsetDateTime.parse(from), OffsetDateTime.parse(to), probability);
    }

    private static class StubWeatherDetailService extends WeatherDetailService {
        private final WeatherDetailResponse response;
        int calls;

        private StubWeatherDetailService(WeatherDetailResponse response) {
            super(null, null, null, null);
            this.response = response;
        }

        @Override public WeatherDetailResponse getCurrentAndNextDay() {
            calls++;
            return response;
        }
    }
}
