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
        return restClient.get()
                .uri(FORECAST_API_URL)
                .retrieve()
                .body(JsonNode.class);
    }
}
