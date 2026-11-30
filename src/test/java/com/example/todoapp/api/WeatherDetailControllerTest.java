package com.example.todoapp.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class WeatherDetailControllerTest {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-30T01:30:00Z"), ZoneId.of("UTC"));

    @Test
    void servesDetailEndpointWithIsoDateTimesAndDuration() throws Exception {
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new WeatherDetailController(service(true))).build();

        String body = mvc.perform(get("/api/weather/detail"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode json = MAPPER.readTree(body);

        assertEquals("140010", json.path("areaCode").asText());
        assertEquals("2026-11-30T00:00:00+09:00", json.path("periodStart").asText());
        assertEquals("2026-12-02T00:00:00+09:00", json.path("periodEnd").asText());
        assertEquals("2026-11-30T11:00:00+09:00", json.path("timeSeriesReportDateTime").asText());
        assertEquals("2026-11-30T11:05:00+09:00", json.path("precipitationReportDateTime").asText());
        assertEquals("2026-11-30T09:00:00+09:00", json.path("threeHourlyForecasts").path(0).path("dateTime").asText());
        assertEquals("PT3H", json.path("threeHourlyForecasts").path(0).path("duration").asText());
        assertEquals(0, json.path("threeHourlyForecasts").path(0).path("temperature").asInt());
        assertEquals("2026-11-30T06:00:00+09:00", json.path("precipitationForecasts").path(0).path("startDateTime").asText());
        assertEquals("2026-11-30T12:00:00+09:00", json.path("precipitationForecasts").path(0).path("endDateTime").asText());
        assertEquals(0, json.path("precipitationForecasts").path(0).path("probability").asInt());
        assertEquals("2026-11-30T10:30:00+09:00", json.path("timeSeriesCache").path("lastSuccessfulAt").asText());
        assertTrue(json.path("timeSeriesCache").path("lastFailureAt").isNull());
    }

    @Test
    void retainsSameResponseShapeWhenBothSourcesAreUnavailable() throws Exception {
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new WeatherDetailController(service(false))).build();
        String body = mvc.perform(get("/api/weather/detail"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode json = MAPPER.readTree(body);

        assertEquals(false, json.path("timeSeriesAvailable").asBoolean());
        assertEquals(false, json.path("precipitationAvailable").asBoolean());
        assertTrue(json.path("threeHourlyForecasts").isArray());
        assertTrue(json.path("threeHourlyForecasts").isEmpty());
        assertTrue(json.path("precipitationForecasts").isArray());
        assertTrue(json.path("precipitationForecasts").isEmpty());
        assertTrue(json.path("pointName").isNull());
        assertTrue(json.has("timeSeriesCache"));
        assertTrue(json.has("precipitationCache"));
    }

    @Test
    void serializesFailureTimeWithSecondsAndKeepsTokyoOffset() throws Exception {
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new WeatherDetailController(service(true, true))).build();
        String body = mvc.perform(get("/api/weather/detail"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode json = MAPPER.readTree(body);

        assertEquals("2026-11-30T10:10:00+09:00",
                json.path("timeSeriesCache").path("lastSuccessfulAt").asText());
        assertEquals("2026-11-30T10:29:00+09:00",
                json.path("timeSeriesCache").path("lastFailureAt").asText());
        assertTrue(json.path("timeSeriesCache").path("stale").asBoolean());
        assertTrue(json.path("timeSeriesCache").path("updateFailed").asBoolean());
    }

    private WeatherDetailService service(boolean available) throws Exception {
        return service(available, false);
    }

    private WeatherDetailService service(boolean available, boolean stale) throws Exception {
        ForecastFetchResult timeSeriesResult = available
                ? forecastResult(MAPPER.readTree("""
                        {
                          "firstAreaCode":"140010","publishingOffice":"横浜地方気象台",
                          "reportDateTime":"2026-11-30T11:00:00+09:00",
                          "areaTimeSeries":{
                            "timeDefines":[{"dateTime":"2026-11-30T09:00:00+09:00","duration":"PT3H"}],
                            "weather":["晴れ"],"wind":[{"direction":"南","speed":2,"range":"3 5"}]},
                          "pointTimeSeries":{"pointNameJP":"横浜","timeDefines":[{"dateTime":"2026-11-30T09:00:00+09:00"}],"temperature":[0]}
                        }
                        """), stale)
                : unavailable();
        ForecastFetchResult precipitationResult = available
                ? forecastResult(MAPPER.readTree("""
                        [{"reportDatetime":"2026-11-30T11:05:00+09:00","timeSeries":[{
                          "timeDefines":["2026-11-30T06:00:00+09:00"],
                          "areas":[{"area":{"code":"140010"},"pops":["0"]}]}]}]
                        """), stale)
                : unavailable();
        return new WeatherDetailService(new StubTimeSeriesClient(timeSeriesResult),
                new TimeSeriesWeatherParser(), new StubJmaClient(precipitationResult),
                new PrecipitationForecastParser(), CLOCK);
    }

    private ForecastFetchResult success(JsonNode json) {
        return new ForecastFetchResult(json, CLOCK.instant(), CLOCK.instant().plusSeconds(900), null, null,
                true, false, ForecastFetchResult.State.UPDATED);
    }

    private ForecastFetchResult forecastResult(JsonNode json, boolean stale) {
        if (!stale) return success(json);
        return new ForecastFetchResult(json, CLOCK.instant().minusSeconds(20 * 60L),
                CLOCK.instant().minusSeconds(5 * 60L), CLOCK.instant().minusSeconds(60),
                CLOCK.instant().plusSeconds(60), false, true, ForecastFetchResult.State.STALE_CACHE);
    }

    private ForecastFetchResult unavailable() {
        return new ForecastFetchResult(null, null, null, CLOCK.instant(), CLOCK.instant().plusSeconds(60),
                false, false, ForecastFetchResult.State.UNAVAILABLE_NO_CACHE);
    }

    private static final class StubTimeSeriesClient extends TimeSeriesWeatherClient {
        private final ForecastFetchResult result;
        private StubTimeSeriesClient(ForecastFetchResult result) { this.result = result; }
        @Override public ForecastFetchResult fetchForecastResult() { return result; }
    }

    private static final class StubJmaClient extends JmaForecastClient {
        private final ForecastFetchResult result;
        private StubJmaClient(ForecastFetchResult result) { this.result = result; }
        @Override public ForecastFetchResult fetchForecastResult() { return result; }
    }
}
