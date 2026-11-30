package com.example.todoapp.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.OffsetDateTime;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class PrecipitationForecastParserTest {

    private static final JsonMapper JSON_MAPPER = JsonMapper.builder().build();
    private final PrecipitationForecastParser parser = new PrecipitationForecastParser();

    @Test
    void selectsEasternKanagawaAndSortsSixHourPeriodsAcrossYearBoundary() throws Exception {
        String json = """
                [
                  {
                    "reportDatetime":"2026-12-31T11:00:00+09:00",
                    "timeSeries":[
                      {
                        "timeDefines":["2026-12-31T12:00:00+09:00"],
                        "areas":[{"area":{"code":"140020"},"pops":["99"]}]
                      },
                      {
                        "timeDefines":[
                          "2027-01-01T00:00:00+09:00",
                          "2026-12-31T18:00:00+09:00",
                          "2027-01-01T06:00:00+09:00",
                          "2027-01-01T12:00:00+09:00",
                          "2027-01-01T18:00:00+09:00"
                        ],
                        "areas":[
                          {"area":{"code":"140020"},"pops":["99","99","99","99","99"]},
                          {"area":{"code":"140010"},"pops":["0","45","",101,-1]}
                        ]
                      }
                    ]
                  }
                ]
                """;

        PrecipitationForecastData result = parser.parse(JSON_MAPPER.readTree(json));

        assertEquals("140010", result.areaCode());
        assertEquals(OffsetDateTime.parse("2026-12-31T11:00+09:00"), result.reportDateTime());
        assertEquals(5, result.forecasts().size());
        assertEquals(OffsetDateTime.parse("2026-12-31T18:00+09:00"),
                result.forecasts().get(0).startDateTime());
        assertEquals(OffsetDateTime.parse("2027-01-01T00:00+09:00"),
                result.forecasts().get(0).endDateTime());
        assertEquals(45, result.forecasts().get(0).probability());

        PrecipitationForecast zeroProbability = findByStart(result, "2027-01-01T00:00+09:00");
        assertEquals(OffsetDateTime.parse("2027-01-01T06:00+09:00"), zeroProbability.endDateTime());
        assertEquals(0, zeroProbability.probability());

        assertNull(findByStart(result, "2027-01-01T06:00+09:00").probability());
        assertNull(findByStart(result, "2027-01-01T12:00+09:00").probability());
        assertNull(findByStart(result, "2027-01-01T18:00+09:00").probability());
    }

    @Test
    void keepsMissingPeriodsWhenThereAreFewerProbabilityValuesThanTimes() throws Exception {
        String json = """
                {
                  "reportDatetime":"2026-04-30T17:00:00+09:00",
                  "timeSeries":[{
                    "timeDefines":[
                      "2026-05-01T06:00:00+09:00",
                      "2026-05-01T00:00:00+09:00",
                      "2026-05-01T12:00:00+09:00",
                      "2026-05-01T18:00:00+09:00"
                    ],
                    "areas":[{"area":{"code":"140010"},"pops":["20",null,"80"]}]
                  }]
                }
                """;

        PrecipitationForecastData result = parser.parse(JSON_MAPPER.readTree(json));

        assertEquals(4, result.forecasts().size());
        assertEquals(OffsetDateTime.parse("2026-05-01T00:00+09:00"),
                result.forecasts().get(0).startDateTime());
        assertNull(result.forecasts().get(0).probability());
        assertEquals(20, result.forecasts().get(1).probability());
        assertEquals(80, result.forecasts().get(2).probability());
        assertNull(result.forecasts().get(3).probability());
        for (PrecipitationForecast forecast : result.forecasts()) {
            assertEquals(forecast.startDateTime().plusHours(6), forecast.endDateTime());
        }
    }

    @Test
    void returnsEmptyListWhenTargetAreaIsNotPresent() throws Exception {
        String json = """
                [{
                  "reportDatetime":"2026-12-31T17:00:00+09:00",
                  "timeSeries":[{
                    "timeDefines":["2026-12-31T18:00:00+09:00"],
                    "areas":[{"area":{"code":"140020"},"pops":["20"]}]
                  }]
                }]
                """;

        PrecipitationForecastData result = parser.parse(JSON_MAPPER.readTree(json));

        assertEquals("140010", result.areaCode());
        assertEquals(0, result.forecasts().size());
    }

    private PrecipitationForecast findByStart(PrecipitationForecastData result, String start) {
        OffsetDateTime dateTime = OffsetDateTime.parse(start);
        return result.forecasts().stream()
                .filter(forecast -> dateTime.equals(forecast.startDateTime()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("降水確率の開始日時が見つかりません: " + start));
    }
}
