package com.example.todoapp.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class WeatherDetailServiceTest {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-30T01:30:00Z"), ZoneId.of("UTC"));

    @Test
    void returnsSortedIndependentForecastsAndTomorrowMidnightTemperature() throws Exception {
        WeatherDetailResponse response = service(timeSeries(TIME_SERIES_JSON), precipitation(PRECIPITATION_JSON))
                .getCurrentAndNextDay();

        assertTrue(response.timeSeriesAvailable());
        assertTrue(response.precipitationAvailable());
        assertEquals("140010", response.areaCode());
        assertEquals("横浜", response.pointName());
        assertEquals("横浜地方気象台", response.publishingOffice());
        assertEquals("気象庁", response.informationSource());
        assertEquals("2026-11-30T00:00+09:00", response.periodStart().toString());
        assertEquals("2026-12-02T00:00+09:00", response.periodEnd().toString());
        assertEquals("2026-11-30T11:00+09:00", response.timeSeriesReportDateTime().toString());
        assertEquals("2026-11-30T11:05+09:00", response.precipitationReportDateTime().toString());

        assertEquals(4, response.threeHourlyForecasts().size());
        assertEquals("2026-11-30T09:00+09:00", response.threeHourlyForecasts().getFirst().dateTime().toString());
        assertEquals(0, response.threeHourlyForecasts().getFirst().temperature());
        ThreeHourlyWeatherForecast finalPoint = response.threeHourlyForecasts().getLast();
        assertEquals("2026-12-02T00:00+09:00", finalPoint.dateTime().toString());
        assertEquals(5, finalPoint.temperature());
        assertNull(finalPoint.weather());
        assertNull(finalPoint.duration());
        assertEquals(3, response.precipitationForecasts().size());
        assertEquals(0, response.precipitationForecasts().getFirst().probability());
        assertEquals("2026-11-30T06:00+09:00", response.precipitationForecasts().getFirst().startDateTime().toString());
        assertTrue(response.precipitationForecasts().get(0).endDateTime()
                .isAfter(Instant.parse("2026-11-30T01:30:00Z").atZone(ZoneId.of("Asia/Tokyo")).toOffsetDateTime()));
        assertEquals(CLOCK.instant().atZone(ZoneId.of("Asia/Tokyo")).toOffsetDateTime().toString(),
                response.timeSeriesCache().lastSuccessfulAt().toString());
        assertFalse(response.timeSeriesCache().stale());
    }

    @Test
    void excludesEndedPeriodsAndKeepsActiveAndFutureForecasts() throws Exception {
        WeatherDetailResponse result = service(timeSeries(TIME_SERIES_JSON), precipitation(PRECIPITATION_JSON))
                .getCurrentAndNextDay();

        // At 10:30 JST the 06:00 weather period and the 00:00 rain period have ended.
        assertEquals(java.util.List.of("晴れ", "曇り", "雨"), result.threeHourlyForecasts().stream()
                .filter(item -> item.duration() != null).map(ThreeHourlyWeatherForecast::weather).toList());
        assertEquals(java.util.List.of("南", "南西", "西"), result.threeHourlyForecasts().stream()
                .filter(item -> item.duration() != null).map(ThreeHourlyWeatherForecast::windDirection).toList());
        assertEquals(java.util.List.of(0, 30, 50), result.precipitationForecasts().stream()
                .map(PrecipitationForecast::probability).toList());
        ThreeHourlyWeatherForecast endpoint = result.threeHourlyForecasts().getLast();
        assertEquals(result.periodEnd(), endpoint.dateTime());
        assertEquals(5, endpoint.temperature());
        assertNull(endpoint.duration());
    }

    @Test
    void excludesWeatherAndRainEndingExactlyAtNoon() throws Exception {
        Clock noon = Clock.fixed(Instant.parse("2026-11-30T03:00:00Z"), ZoneId.of("Asia/Tokyo"));
        WeatherDetailResponse result = new WeatherDetailService(
                timeSeries(timeSeries(TIME_SERIES_JSON)), new TimeSeriesWeatherParser(),
                precipitation(precipitation(PRECIPITATION_JSON)), new PrecipitationForecastParser(), noon)
                .getCurrentAndNextDay();

        assertEquals(noon.instant(), result.threeHourlyForecasts().getFirst().dateTime().toInstant());
        assertEquals(noon.instant(), result.precipitationForecasts().getFirst().startDateTime().toInstant());
    }

    @Test
    void keepsEachSourceIndependentWhenTheOtherCannotBeFetched() throws Exception {
        WeatherDetailResponse timeSeriesOnly = service(timeSeries(TIME_SERIES_JSON), unavailable())
                .getCurrentAndNextDay();
        assertTrue(timeSeriesOnly.timeSeriesAvailable());
        assertFalse(timeSeriesOnly.precipitationAvailable());
        assertFalse(timeSeriesOnly.threeHourlyForecasts().isEmpty());
        assertTrue(timeSeriesOnly.precipitationForecasts().isEmpty());
        assertNull(timeSeriesOnly.precipitationReportDateTime());

        WeatherDetailResponse precipitationOnly = service(unavailable(), precipitation(PRECIPITATION_JSON))
                .getCurrentAndNextDay();
        assertFalse(precipitationOnly.timeSeriesAvailable());
        assertTrue(precipitationOnly.precipitationAvailable());
        assertTrue(precipitationOnly.threeHourlyForecasts().isEmpty());
        assertFalse(precipitationOnly.precipitationForecasts().isEmpty());

        WeatherDetailResponse neither = service(unavailable(), unavailable()).getCurrentAndNextDay();
        assertFalse(neither.timeSeriesAvailable());
        assertFalse(neither.precipitationAvailable());
        assertTrue(neither.threeHourlyForecasts().isEmpty());
        assertTrue(neither.precipitationForecasts().isEmpty());
        assertEquals("140010", neither.areaCode());
    }

    @Test
    void marksStaleCacheAndTreatsParseFailureAsUnavailable() throws Exception {
        ForecastFetchResult stale = new ForecastFetchResult(
                MAPPER.readTree(TIME_SERIES_JSON), Instant.parse("2026-11-30T00:00:00Z"),
                Instant.parse("2026-11-30T00:15:00Z"), Instant.parse("2026-11-30T01:00:00Z"),
                Instant.parse("2026-11-30T01:01:00Z"), false, true, ForecastFetchResult.State.STALE_CACHE);
        WeatherDetailService staleService = service(stale, unavailable());
        WeatherDetailResponse staleResponse = staleService.getCurrentAndNextDay();
        assertTrue(staleResponse.timeSeriesAvailable());
        assertTrue(staleResponse.timeSeriesCache().stale());
        assertTrue(staleResponse.timeSeriesCache().updateFailed());

        TimeSeriesWeatherParser brokenParser = new TimeSeriesWeatherParser() {
            @Override public TimeSeriesWeatherForecast parse(JsonNode source) {
                throw new IllegalArgumentException("bad fixture");
            }
        };
        WeatherDetailResponse parseFailure = new WeatherDetailService(
                timeSeries(successful(timeSeriesNode())), brokenParser, precipitation(unavailable()),
                new PrecipitationForecastParser(), CLOCK).getCurrentAndNextDay();
        assertFalse(parseFailure.timeSeriesAvailable());
        assertTrue(parseFailure.threeHourlyForecasts().isEmpty());
        assertNull(parseFailure.timeSeriesReportDateTime());
    }

    @Test
    void calculatesDisplayPeriodAcrossYearEnd() {
        Clock yearEndClock = Clock.fixed(Instant.parse("2026-12-31T00:00:00Z"), ZoneId.of("UTC"));
        WeatherDetailResponse response = new WeatherDetailService(
                timeSeries(unavailable()), new TimeSeriesWeatherParser(), precipitation(unavailable()),
                new PrecipitationForecastParser(), yearEndClock).getCurrentAndNextDay();

        assertEquals("2026-12-31T00:00+09:00", response.periodStart().toString());
        assertEquals("2027-01-02T00:00+09:00", response.periodEnd().toString());
    }

    private WeatherDetailService service(ForecastFetchResult timeSeries, ForecastFetchResult precipitation) {
        return new WeatherDetailService(timeSeries(timeSeries), new TimeSeriesWeatherParser(),
                precipitation(precipitation), new PrecipitationForecastParser(), CLOCK);
    }

    private StubTimeSeriesClient timeSeries(ForecastFetchResult result) {
        return new StubTimeSeriesClient(result);
    }

    private StubPrecipitationClient precipitation(ForecastFetchResult result) {
        return new StubPrecipitationClient(result);
    }

    private ForecastFetchResult timeSeries(String json) throws Exception {
        return successful(MAPPER.readTree(json));
    }

    private ForecastFetchResult precipitation(String json) throws Exception {
        return successful(MAPPER.readTree(json));
    }

    private JsonNode timeSeriesNode() throws Exception { return MAPPER.readTree(TIME_SERIES_JSON); }

    private ForecastFetchResult successful(JsonNode json) {
        return new ForecastFetchResult(json, CLOCK.instant(), CLOCK.instant().plusSeconds(900), null, null,
                true, false, ForecastFetchResult.State.UPDATED);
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

    private static final class StubPrecipitationClient extends JmaForecastClient {
        private final ForecastFetchResult result;
        private StubPrecipitationClient(ForecastFetchResult result) { this.result = result; }
        @Override public ForecastFetchResult fetchForecastResult() { return result; }
    }

    private static final String TIME_SERIES_JSON = """
            {
              "firstAreaCode":"140010",
              "publishingOffice":"横浜地方気象台",
              "reportDateTime":"2026-11-30T11:00:00+09:00",
              "areaTimeSeries":{
                "timeDefines":[
                  {"dateTime":"2026-11-29T21:00:00+09:00","duration":"PT3H"},
                  {"dateTime":"2026-11-30T06:00:00+09:00","duration":"PT3H"},
                  {"dateTime":"2026-11-30T09:00:00+09:00","duration":"PT3H"},
                  {"dateTime":"2026-11-30T12:00:00+09:00","duration":"PT3H"},
                  {"dateTime":"2026-12-01T21:00:00+09:00","duration":"PT3H"},
                  {"dateTime":"2026-12-02T00:00:00+09:00","duration":"PT3H"}
                ],
                "weather":["前日","雪","晴れ","曇り","雨","雨"],
                "wind":[
                  {"direction":"東","speed":1,"range":"0 2"},
                  {"direction":"北","speed":1,"range":"0 2"},
                  {"direction":"南","speed":2,"range":"3 5"},
                  {"direction":"南西","speed":3,"range":"6 9"},
                  {"direction":"西","speed":4,"range":"10 14"},
                  {"direction":"北西","speed":5,"range":"15 19"}
                ]
              },
              "pointTimeSeries":{
                "pointNameJP":"横浜",
                "timeDefines":[
                  {"dateTime":"2026-11-29T21:00:00+09:00"},
                  {"dateTime":"2026-11-30T09:00:00+09:00"},
                  {"dateTime":"2026-11-30T12:00:00+09:00"},
                  {"dateTime":"2026-12-01T21:00:00+09:00"},
                  {"dateTime":"2026-12-02T00:00:00+09:00"}
                ],
                "temperature":[-1,0,4,3,5]
              }
            }
            """;

    private static final String PRECIPITATION_JSON = """
            [{
              "reportDatetime":"2026-11-30T11:05:00+09:00",
              "timeSeries":[{
                "timeDefines":[
                  "2026-11-29T18:00:00+09:00",
                  "2026-11-30T00:00:00+09:00",
                  "2026-11-30T06:00:00+09:00",
                  "2026-11-30T12:00:00+09:00",
                  "2026-12-01T18:00:00+09:00",
                  "2026-12-02T00:00:00+09:00"
                ],
                "areas":[{"area":{"code":"140010"},"pops":["5","10","0","30","50","90"]}]
              }]
            }]
            """;
}
