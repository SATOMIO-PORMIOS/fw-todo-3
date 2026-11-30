package com.example.todoapp.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class WeatherClientTest {

    private static final JsonMapper JSON_MAPPER = JsonMapper.builder().build();

    @Test
    void keepsDailyForecastParsingAndPrioritiesUnchanged() throws Exception {
        WeatherClient client = client(JSON_MAPPER.readTree(FORECAST_JSON));

        WeatherClient.WeatherResult result = client.getWeather(null, null);

        assertFalse(result.unavailable());
        assertEquals(10, result.weatherByDate().size());
        assertEquals(new WeatherClient.WeatherDay("短期の天気", 16, 5, false),
                result.weatherByDate().get("2026-12-01"));
        assertEquals(new WeatherClient.WeatherDay("晴れ", 17, 6, false),
                result.weatherByDate().get("2026-12-02"));
        assertEquals(new WeatherClient.WeatherDay("晴れ時々くもり", 18, null, false),
                result.weatherByDate().get("2026-12-03"));
        assertEquals("晴れ一時雨", result.weatherByDate().get("2026-12-04").weather());
        assertEquals("くもり", result.weatherByDate().get("2026-12-05").weather());
        assertEquals("くもり一時雨", result.weatherByDate().get("2026-12-06").weather());
        assertEquals("雨", result.weatherByDate().get("2026-12-07").weather());
        assertEquals("雨時々晴れ", result.weatherByDate().get("2026-12-08").weather());
        assertEquals("雪", result.weatherByDate().get("2026-12-09").weather());
        assertEquals(new WeatherClient.WeatherDay("雪", null, 13, false),
                result.weatherByDate().get("2026-12-09"));
        assertEquals("", result.weatherByDate().get("2026-12-10").weather());
        assertTrue(result.weatherByDate().values().stream().allMatch(day -> !day.fiveDayAverage()));
    }

    @Test
    void filtersTheRequestedDateRange() throws Exception {
        WeatherClient client = client(JSON_MAPPER.readTree(FORECAST_JSON));

        WeatherClient.WeatherResult result = client.getWeather(
                LocalDate.parse("2026-12-03"), LocalDate.parse("2026-12-04"));

        assertFalse(result.unavailable());
        assertEquals(2, result.weatherByDate().size());
        assertTrue(result.weatherByDate().containsKey("2026-12-03"));
        assertTrue(result.weatherByDate().containsKey("2026-12-04"));
    }

    @Test
    void returnsUnavailableForNullEmptyMalformedJsonAndFetchFailure() throws Exception {
        assertUnavailable(client(null));
        assertUnavailable(client(JSON_MAPPER.readTree("[]")));
        assertUnavailable(client(JSON_MAPPER.readTree("{\"notForecast\":true}")));
        assertUnavailable(new WeatherClient(new StubJmaForecastClient(null, true)));
    }

    private WeatherClient client(JsonNode forecast) {
        return new WeatherClient(new StubJmaForecastClient(forecast, false));
    }

    private void assertUnavailable(WeatherClient client) {
        WeatherClient.WeatherResult result = client.getWeather(null, null);
        assertTrue(result.unavailable());
        assertTrue(result.weatherByDate().isEmpty());
    }

    /** 固定JSONを返すだけの取得元です。fetchForecastの外部通信は呼びません。 */
    private static class StubJmaForecastClient extends JmaForecastClient {
        private final JsonNode forecast;
        private final boolean fail;

        private StubJmaForecastClient(JsonNode forecast, boolean fail) {
            this.forecast = forecast;
            this.fail = fail;
        }

        @Override
        public JsonNode fetchForecast() {
            if (fail) throw new IllegalStateException("テスト用の取得失敗");
            return forecast;
        }

        @Override
        public ForecastFetchResult fetchForecastResult() {
            if (fail) {
                return new ForecastFetchResult(null, null, null, Instant.EPOCH, Instant.EPOCH,
                        false, false, ForecastFetchResult.State.UNAVAILABLE_NO_CACHE);
            }
            return new ForecastFetchResult(forecast, Instant.EPOCH, Instant.MAX, null, null,
                    true, false, ForecastFetchResult.State.UPDATED);
        }
    }

    private static final String FORECAST_JSON = """
            [
              {
                "reportDatetime":"2026-12-01T11:00:00+09:00",
                "timeSeries":[
                  {
                    "timeDefines":["2026-12-01T00:00:00+09:00"],
                    "areas":[
                      {"area":{"code":"140010"},"weathers":["短期の天気"]},
                      {"area":{"code":"140020"},"weathers":["対象外の天気"]}
                    ]
                  }
                ]
              },
              {
                "reportDatetime":"2026-12-01T11:00:00+09:00",
                "timeSeries":[
                  {
                    "timeDefines":[
                      "2026-12-01T00:00:00+09:00",
                      "2026-12-02T00:00:00+09:00",
                      "2026-12-03T00:00:00+09:00",
                      "2026-12-04T00:00:00+09:00",
                      "2026-12-05T00:00:00+09:00",
                      "2026-12-06T00:00:00+09:00",
                      "2026-12-07T00:00:00+09:00",
                      "2026-12-08T00:00:00+09:00",
                      "2026-12-09T00:00:00+09:00",
                      "2026-12-10T00:00:00+09:00"
                    ],
                    "areas":[{"area":{"code":"140000"},"weatherCodes":["300","100","101","102","200","202","300","301","400","999"]}]
                  },
                  {
                    "timeDefines":[
                      "2026-12-01T00:00:00+09:00",
                      "2026-12-02T00:00:00+09:00",
                      "2026-12-03T00:00:00+09:00",
                      "2026-12-04T00:00:00+09:00",
                      "2026-12-05T00:00:00+09:00",
                      "2026-12-06T00:00:00+09:00",
                      "2026-12-07T00:00:00+09:00",
                      "2026-12-08T00:00:00+09:00",
                      "2026-12-09T00:00:00+09:00",
                      "2026-12-10T00:00:00+09:00"
                    ],
                    "areas":[{"area":{"code":"46106"},"tempsMax":["16","17","18","19","20","21","22","23","","24"],"tempsMin":["5","6","","8","9","10","11","12","13","14"]}]
                  }
                ]
              }
            ]
            """;
}
