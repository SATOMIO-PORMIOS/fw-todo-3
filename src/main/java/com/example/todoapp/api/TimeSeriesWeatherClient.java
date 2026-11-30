package com.example.todoapp.api;

import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;

/** 気象庁の地域時系列予報JSONを取得するクライアントです。 */
@Component
public class TimeSeriesWeatherClient {

    private static final String TIME_SERIES_WEATHER_API_URL =
            "https://www.jma.go.jp/bosai/jmatile/data/wdist/VPFD/140010.json";

    private final RestClient restClient;
    private final ForecastJsonCache cache = new ForecastJsonCache("地域時系列予報");

    public TimeSeriesWeatherClient() {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(5));
        this.restClient = RestClient.builder()
                .requestFactory(requestFactory)
                .build();
    }

    /**
     * 地域時系列予報のJSONを取得します。戻り値は後続処理で項目を読み取れるJsonNodeです。
     * 通信、HTTP応答、JSON解析のいずれかに失敗した場合は原因を含めて例外を返します。
     */
    public JsonNode fetchForecast() {
        ForecastFetchResult result = fetchForecastResult();
        if (!result.available()) {
            throw new IllegalStateException("地域時系列予報JSONを取得できず、利用可能なキャッシュもありません。");
        }
        return result.json();
    }

    /** JSONと取得時刻・古いキャッシュ利用状態をまとめて返します。 */
    public ForecastFetchResult fetchForecastResult() {
        return cache.get(this::fetchFromJma, TimeSeriesWeatherClient::isValidForecast);
    }

    private JsonNode fetchFromJma() {
        try {
            JsonNode forecast = restClient.get()
                    .uri(TIME_SERIES_WEATHER_API_URL)
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .body(JsonNode.class);

            return forecast;
        } catch (RestClientException | IllegalStateException exception) {
            throw new IllegalStateException("気象庁の地域時系列予報JSONを取得・解析できませんでした。", exception);
        }
    }

    private static boolean isValidForecast(JsonNode forecast) {
        return forecast.isObject()
                && "140010".equals(forecast.path("firstAreaCode").asText())
                && !forecast.path("reportDateTime").asText("").isBlank()
                && forecast.path("areaTimeSeries").path("timeDefines").isArray()
                && forecast.path("areaTimeSeries").path("weather").isArray()
                && forecast.path("areaTimeSeries").path("wind").isArray()
                && !forecast.path("areaTimeSeries").path("timeDefines").isEmpty()
                && forecast.path("pointTimeSeries").path("timeDefines").isArray()
                && forecast.path("pointTimeSeries").path("temperature").isArray()
                && !forecast.path("pointTimeSeries").path("pointNameJP").asText("").isBlank();
    }
}
