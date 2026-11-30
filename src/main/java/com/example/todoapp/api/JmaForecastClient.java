package com.example.todoapp.api;

import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

/** 気象庁の短期・週間予報JSONを取得します。JSONの解析は行いません。 */
@Component
public class JmaForecastClient {

    private static final String FORECAST_API_URL =
            "https://www.jma.go.jp/bosai/forecast/data/forecast/140000.json";

    private final RestClient restClient;
    private final ForecastJsonCache cache = new ForecastJsonCache("短期・週間予報");

    public JmaForecastClient() {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(5));
        this.restClient = RestClient.builder()
                .requestFactory(requestFactory)
                .build();
    }

    /** 気象庁から予報JSONを取得してJsonNodeで返します。 */
    public JsonNode fetchForecast() {
        ForecastFetchResult result = fetchForecastResult();
        if (!result.available()) {
            throw new IllegalStateException("短期・週間予報JSONを取得できず、利用可能なキャッシュもありません。");
        }
        return result.json();
    }

    /** JSONと取得時刻・古いキャッシュ利用状態をまとめて返します。 */
    public ForecastFetchResult fetchForecastResult() {
        return cache.get(() -> restClient.get()
                        .uri(FORECAST_API_URL)
                        .retrieve()
                        .body(JsonNode.class), JmaForecastClient::isValidForecast);
    }

    private static boolean isValidForecast(JsonNode forecast) {
        if (!forecast.isArray() || forecast.isEmpty()) return false;
        for (JsonNode publication : forecast) {
            JsonNode seriesList = publication.path("timeSeries");
            if (!publication.isObject()
                    || publication.path("reportDatetime").asText("").isBlank()
                    || !seriesList.isArray()
                    || seriesList.isEmpty()) continue;
            for (JsonNode series : seriesList) {
                JsonNode times = series.path("timeDefines");
                JsonNode areas = series.path("areas");
                if (!times.isArray() || times.isEmpty() || !areas.isArray()) continue;
                for (JsonNode area : areas) {
                    String code = area.path("area").path("code").asText("");
                    if (!code.isBlank() && (area.has("weathers") || area.has("weatherCodes")
                            || area.has("tempsMax") || area.has("pops"))) return true;
                }
            }
        }
        return false;
    }
}
