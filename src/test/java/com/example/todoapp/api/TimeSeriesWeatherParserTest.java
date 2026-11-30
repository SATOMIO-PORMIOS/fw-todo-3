package com.example.todoapp.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Comparator;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class TimeSeriesWeatherParserTest {

    private static final JsonMapper JSON_MAPPER = JsonMapper.builder().build();
    private final TimeSeriesWeatherParser parser = new TimeSeriesWeatherParser();

    @Test
    void parsesMetadataAndMergesTwelveAreaEntriesWithThirteenTemperatureEntries() throws Exception {
        TimeSeriesWeatherForecast result = parser.parse(JSON_MAPPER.readTree(FIXTURE));

        assertEquals("140010", result.firstAreaCode());
        assertEquals("横浜地方気象台", result.publishingOffice());
        assertEquals(OffsetDateTime.parse("2026-12-30T11:00+09:00"), result.reportDateTime());
        assertEquals("横浜", result.pointNameJP());
        assertEquals(13, result.forecasts().size());
        assertEquals(result.forecasts().stream().sorted(Comparator.comparing(ThreeHourlyWeatherForecast::dateTime)).toList(),
                result.forecasts());

        ThreeHourlyWeatherForecast first = result.forecasts().get(0);
        assertEquals(OffsetDateTime.parse("2026-12-30T12:00+09:00"), first.dateTime());
        assertEquals(Duration.ofHours(3), first.duration());
        assertEquals("晴れ", first.weather());
        assertEquals(0, first.temperature());
        assertEquals("南西", first.windDirection());
        assertEquals(4, first.windSpeedLevel());
        assertEquals(10, first.windSpeedMin());
        assertEquals(14, first.windSpeedMax());

        assertWindRange(result, 1, 1, 0, 2);
        assertWindRange(result, 2, 2, 3, 5);
        assertWindRange(result, 4, 3, 6, 9);
        assertWindRange(result, 5, 6, 20, null);
        assertWindRange(result, 6, 5, 15, 19);

        ThreeHourlyWeatherForecast negativeTemperature = result.forecasts().get(1);
        assertEquals(-3, negativeTemperature.temperature());
        ThreeHourlyWeatherForecast missingTemperature = result.forecasts().get(2);
        assertNull(missingTemperature.temperature());
        assertNull(result.forecasts().get(3).temperature());

        ThreeHourlyWeatherForecast highWind = result.forecasts().get(5);
        assertEquals(6, highWind.windSpeedLevel());
        assertEquals(20, highWind.windSpeedMin());
        assertNull(highWind.windSpeedMax());

        OffsetDateTime invalidWindRangeDateTime = OffsetDateTime.parse("2026-12-30T21:00+09:00");
        ThreeHourlyWeatherForecast invalidWindRange = result.forecasts().stream()
                .filter(forecast -> invalidWindRangeDateTime.equals(forecast.dateTime()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("不正な風速範囲の予報日時が見つかりません。"));
        assertEquals(99, invalidWindRange.windSpeedLevel());
        assertNull(invalidWindRange.windSpeedMin());
        assertNull(invalidWindRange.windSpeedMax());

        ThreeHourlyWeatherForecast finalTemperatureOnly = result.forecasts().get(12);
        assertEquals(OffsetDateTime.parse("2027-01-01T00:00+09:00"), finalTemperatureOnly.dateTime());
        assertNull(finalTemperatureOnly.duration());
        assertNull(finalTemperatureOnly.weather());
        assertNull(finalTemperatureOnly.windDirection());
        assertEquals(18, finalTemperatureOnly.temperature());
    }

    @Test
    void mergesByInstantWhenSeriesStartAtDifferentTimesAndNormalizesToJapanTime() throws Exception {
        String json = """
                {
                  "firstAreaCode":"140010",
                  "publishingOffice":"横浜地方気象台",
                  "reportDateTime":"2026-12-31T11:00:00+09:00",
                  "areaTimeSeries":{
                    "timeDefines":[{"dateTime":"2026-12-31T18:00:00+09:00","duration":"PT3H"}],
                    "weather":["雨"],
                    "wind":[{"direction":"北","speed":1,"range":"0 2"}]
                  },
                  "pointTimeSeries":{
                    "pointNameJP":"横浜",
                    "timeDefines":[
                      {"dateTime":"2026-12-31T15:00:00+09:00"},
                      {"dateTime":"2026-12-31T09:00:00Z"}
                    ],
                    "temperature":[7,-2]
                  }
                }
                """;

        TimeSeriesWeatherForecast result = parser.parse(JSON_MAPPER.readTree(json));

        assertEquals(2, result.forecasts().size());
        assertEquals(OffsetDateTime.parse("2026-12-31T15:00+09:00"), result.forecasts().get(0).dateTime());
        assertEquals(7, result.forecasts().get(0).temperature());
        assertNull(result.forecasts().get(0).weather());
        assertEquals(OffsetDateTime.parse("2026-12-31T18:00+09:00"), result.forecasts().get(1).dateTime());
        assertEquals(-2, result.forecasts().get(1).temperature());
        assertEquals("雨", result.forecasts().get(1).weather());
    }

    @Test
    void missingArraysAndEmptyValuesRemainMissingInsteadOfBecomingZero() throws Exception {
        String json = """
                {
                  "firstAreaCode":"140010",
                  "areaTimeSeries":{"timeDefines":[{"dateTime":"2027-01-01T00:00:00+09:00","duration":"PT3H"}]},
                  "pointTimeSeries":{"timeDefines":[{"dateTime":"2027-01-01T00:00:00+09:00"}],"temperature":[null]}
                }
                """;

        ThreeHourlyWeatherForecast forecast = parser.parse(JSON_MAPPER.readTree(json)).forecasts().get(0);

        assertNotNull(forecast.dateTime());
        assertEquals(Duration.ofHours(3), forecast.duration());
        assertNull(forecast.weather());
        assertNull(forecast.temperature());
        assertNull(forecast.windDirection());
        assertNull(forecast.windSpeedLevel());
        assertNull(forecast.windSpeedMin());
        assertNull(forecast.windSpeedMax());
    }

    private static final String FIXTURE = """
            {
              "firstAreaCode":"140010",
              "publishingOffice":"横浜地方気象台",
              "reportDateTime":"2026-12-30T11:00:00+09:00",
              "infoType":"発表",
              "areaTimeSeries":{
                "timeDefines":[
                  {"dateTime":"2026-12-30T12:00:00+09:00","duration":"PT3H"},
                  {"dateTime":"2026-12-30T15:00:00+09:00","duration":"PT3H"},
                  {"dateTime":"2026-12-30T18:00:00+09:00","duration":"PT3H"},
                  {"dateTime":"2026-12-30T21:00:00+09:00","duration":"PT3H"},
                  {"dateTime":"2026-12-31T00:00:00+09:00","duration":"PT3H"},
                  {"dateTime":"2026-12-31T03:00:00+09:00","duration":"PT3H"},
                  {"dateTime":"2026-12-31T06:00:00+09:00","duration":"PT3H"},
                  {"dateTime":"2026-12-31T09:00:00+09:00","duration":"PT3H"},
                  {"dateTime":"2026-12-31T12:00:00+09:00","duration":"PT3H"},
                  {"dateTime":"2026-12-31T15:00:00+09:00","duration":"PT3H"},
                  {"dateTime":"2026-12-31T18:00:00+09:00","duration":"PT3H"},
                  {"dateTime":"2026-12-31T21:00:00+09:00","duration":"PT3H"}
                ],
                "weather":["晴れ","晴れ","",null,"雨","雨","くもり","くもり","晴れ","晴れ","雪","雪"],
                "wind":[
                  {"direction":"南西","speed":4,"range":"10 14"},
                  {"direction":"北","speed":1,"range":"0 2"},
                  {"direction":"北東","speed":2,"range":"3 5"},
                  {"direction":"東","speed":99,"range":"invalid"},
                  {"direction":"南","speed":3,"range":"6 9"},
                  {"direction":"南東","speed":6,"range":"20 INF"},
                  {"direction":"西","speed":5,"range":"15 19"},
                  {"direction":"北西","speed":1,"range":"0 2"},
                  {"direction":"南西","speed":2,"range":"3 5"},
                  {"direction":"北","speed":3,"range":"6 9"},
                  {"direction":"東","speed":4,"range":"10 14"},
                  {"direction":"南","speed":5,"range":"15 19"}
                ]
              },
              "pointTimeSeries":{
                "pointNameJP":"横浜",
                "pointNameEN":"Yokohama",
                "timeDefines":[
                  {"dateTime":"2026-12-30T12:00:00+09:00"},
                  {"dateTime":"2026-12-30T15:00:00+09:00"},
                  {"dateTime":"2026-12-30T18:00:00+09:00"},
                  {"dateTime":"2026-12-30T21:00:00+09:00"},
                  {"dateTime":"2026-12-31T00:00:00+09:00"},
                  {"dateTime":"2026-12-31T03:00:00+09:00"},
                  {"dateTime":"2026-12-31T06:00:00+09:00"},
                  {"dateTime":"2026-12-31T09:00:00+09:00"},
                  {"dateTime":"2026-12-31T12:00:00+09:00"},
                  {"dateTime":"2026-12-31T15:00:00+09:00"},
                  {"dateTime":"2026-12-31T18:00:00+09:00"},
                  {"dateTime":"2026-12-31T21:00:00+09:00"},
                  {"dateTime":"2027-01-01T00:00:00+09:00"}
                ],
                "temperature":[0,-3,null,"",2,3,4,5,6,7,8,9,18],
                "maxTemperature":[""],
                "minTemperature":[""]
              }
            }
            """;

    private void assertWindRange(TimeSeriesWeatherForecast result, int index, int level,
            Integer minimum, Integer maximum) {
        ThreeHourlyWeatherForecast forecast = result.forecasts().get(index);
        assertEquals(level, forecast.windSpeedLevel());
        assertEquals(minimum, forecast.windSpeedMin());
        assertEquals(maximum, forecast.windSpeedMax());
    }
}
