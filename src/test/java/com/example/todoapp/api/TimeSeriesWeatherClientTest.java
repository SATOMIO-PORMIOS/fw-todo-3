package com.example.todoapp.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import tools.jackson.databind.JsonNode;

/** 気象庁への外部通信を伴うため、専用のシステムプロパティ指定時だけ実行します。 */
class TimeSeriesWeatherClientTest {

    @Test
    @EnabledIfSystemProperty(named = "runJmaIntegration", matches = "true")
    void fetchesAndPrintsRegionalTimeSeriesForecast() {
        JsonNode forecast = new TimeSeriesWeatherClient().fetchForecast();

        assertNotNull(forecast);
        assertEquals("140010", forecast.path("firstAreaCode").asText());
        assertFalse(forecast.path("publishingOffice").asText().isBlank());
        assertFalse(forecast.path("reportDateTime").asText().isBlank());

        JsonNode areaTimeSeries = forecast.path("areaTimeSeries");
        JsonNode pointTimeSeries = forecast.path("pointTimeSeries");
        JsonNode weather = areaTimeSeries.path("weather");
        JsonNode wind = areaTimeSeries.path("wind");
        JsonNode temperature = pointTimeSeries.path("temperature");

        assertFalse(areaTimeSeries.isMissingNode());
        assertFalse(pointTimeSeries.isMissingNode());
        assertTrue(weather.isArray(), "areaTimeSeries.weather が配列ではありません。");
        assertTrue(wind.isArray(), "areaTimeSeries.wind が配列ではありません。");
        assertTrue(temperature.isArray(), "pointTimeSeries.temperature が配列ではありません。");
        assertFalse(pointTimeSeries.path("pointNameJP").asText().isBlank());

        System.out.println("地域コード（firstAreaCode）: " + forecast.path("firstAreaCode").asText());
        System.out.println("発表官署（publishingOffice）: " + forecast.path("publishingOffice").asText());
        System.out.println("発表日時（reportDateTime）: " + forecast.path("reportDateTime").asText());
        System.out.println("地点名（pointNameJP）: " + pointTimeSeries.path("pointNameJP").asText());
        System.out.println("天気の配列要素数: " + weather.size());
        System.out.println("風の配列要素数: " + wind.size());
        System.out.println("気温の配列要素数: " + temperature.size());
        System.out.println("天気の先頭データ: " + firstValue(weather));
        System.out.println("風の先頭データ: " + firstValue(wind));
        System.out.println("気温の先頭データ: " + firstValue(temperature));
        System.out.println("取得したJSON全体: " + forecast);
    }

    private String firstValue(JsonNode array) {
        return array.isArray() && !array.isEmpty() ? array.path(0).toString() : "（データなし）";
    }
}
