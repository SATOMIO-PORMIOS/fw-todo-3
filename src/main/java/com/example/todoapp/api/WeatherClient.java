package com.example.todoapp.api;

import tools.jackson.databind.JsonNode;
import java.net.http.HttpClient;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class WeatherClient {

    private static final String WEATHER_API_URL =
            "https://www.jma.go.jp/bosai/forecast/data/forecast/140000.json";
    private final RestClient restClient;

    public WeatherClient() {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(5));
        this.restClient = RestClient.builder().requestFactory(requestFactory).build();
    }

    public WeatherResult getWeather(LocalDate from, LocalDate to) {
        try {
            JsonNode forecast = restClient.get().uri(WEATHER_API_URL).retrieve().body(JsonNode.class);
            if (forecast == null || !forecast.isArray() || forecast.isEmpty()) return unavailable();

            Map<String, WeatherDay> result = new LinkedHashMap<>();
            // 先頭の発表データから、神奈川県東部の日別天気を取ります。
            JsonNode shortTerm = forecast.path(0).path("timeSeries");
            JsonNode weatherSeries = findSeries(shortTerm, "weathers", "140010");
            if (weatherSeries != null) {
                JsonNode times = weatherSeries.path("timeDefines");
                JsonNode area = findArea(weatherSeries, "140010");
                JsonNode weathers = area.path("weathers");
                for (int i = 0; i < Math.min(times.size(), weathers.size()); i++) {
                    LocalDate date = parseDate(times.path(i).asText());
                    if (!inRange(date, from, to)) continue;
                    result.put(date.toString(), new WeatherDay(weathers.path(i).asText(), null, null, false));
                }
            }

            // 2番目の発表データは週間予報です。天気は県東部、気温は横浜を使います。
            if (forecast.size() > 1) {
                JsonNode weekly = forecast.path(1).path("timeSeries");
                JsonNode weeklyWeather = findSeries(weekly, "weatherCodes", "140000");
                if (weeklyWeather != null) {
                    JsonNode times = weeklyWeather.path("timeDefines");
                    JsonNode area = findArea(weeklyWeather, "140000");
                    JsonNode codes = area.path("weatherCodes");
                    for (int i = 0; i < Math.min(times.size(), codes.size()); i++) {
                        LocalDate date = parseDate(times.path(i).asText());
                        if (inRange(date, from, to) && !result.containsKey(date.toString())) {
                            result.put(date.toString(), new WeatherDay(weatherFromCode(codes.path(i).asText()), null, null, false));
                        }
                    }
                }
                JsonNode temperatureSeries = findSeries(weekly, "tempsMax", "46106");
                if (temperatureSeries != null) {
                    JsonNode times = temperatureSeries.path("timeDefines");
                    JsonNode area = findArea(temperatureSeries, "46106");
                    JsonNode maximums = area.path("tempsMax");
                    JsonNode minimums = area.path("tempsMin");
                    for (int i = 0; i < Math.min(times.size(), Math.min(maximums.size(), minimums.size())); i++) {
                        LocalDate date = parseDate(times.path(i).asText());
                        if (!inRange(date, from, to)) continue;
                        String key = date.toString();
                        WeatherDay previous = result.get(key);
                        result.put(key, new WeatherDay(previous == null ? null : previous.weather(),
                                numberOrNull(maximums.path(i).asText()), numberOrNull(minimums.path(i).asText()), false));
                    }
                }
            }

            // JSONの週間天気には「晴れ」などの説明文がないため、天気コードの簡易表示を使います。
            return new WeatherResult(result, false);
        } catch (RuntimeException exception) {
            return unavailable();
        }
    }

    private JsonNode findSeries(JsonNode seriesList, String valueName, String areaCode) {
        for (JsonNode series : seriesList) {
            for (JsonNode area : series.path("areas")) {
                if (area.path("area").path("code").asText().equals(areaCode) && area.has(valueName)) return series;
            }
        }
        return null;
    }

    private JsonNode findArea(JsonNode series, String areaCode) {
        for (JsonNode area : series.path("areas")) {
            if (area.path("area").path("code").asText().equals(areaCode)) return area;
        }
        return null;
    }

    private LocalDate parseDate(String text) {
        return text.length() < 10 ? null : LocalDate.parse(text.substring(0, 10));
    }

    private boolean inRange(LocalDate date, LocalDate from, LocalDate to) {
        return date != null && (from == null || !date.isBefore(from)) && (to == null || !date.isAfter(to));
    }

    private Integer numberOrNull(String value) {
        try { return value == null || value.isBlank() ? null : Integer.valueOf(value); }
        catch (NumberFormatException exception) { return null; }
    }

    private String weatherFromCode(String code) {
        return switch (code) {
            case "100" -> "晴れ";
            case "101", "110" -> "晴れ時々くもり";
            case "102", "112", "201" -> "晴れ一時雨";
            case "200" -> "くもり";
            case "202", "212" -> "くもり一時雨";
            case "300" -> "雨";
            case "301", "311" -> "雨時々晴れ";
            case "400" -> "雪";
            default -> "";
        };
    }

    private WeatherResult unavailable() {
        return new WeatherResult(Collections.emptyMap(), true);
    }

    public record WeatherDay(String weather, Integer maxTemperature, Integer minTemperature, boolean fiveDayAverage) {}
    public record WeatherResult(Map<String, WeatherDay> weatherByDate, boolean unavailable) {}
}
