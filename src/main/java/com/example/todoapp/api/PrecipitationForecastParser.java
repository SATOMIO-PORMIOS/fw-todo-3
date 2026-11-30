package com.example.todoapp.api;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/** 短期予報JSONから神奈川県東部の6時間ごとの降水確率を取り出します。 */
@Component
public class PrecipitationForecastParser {

    private static final String TARGET_AREA_CODE = "140010";
    private static final ZoneId JAPAN_ZONE = ZoneId.of("Asia/Tokyo");

    public PrecipitationForecastData parse(JsonNode source) {
        List<PrecipitationForecast> forecasts = new ArrayList<>();
        OffsetDateTime reportDateTime = null;

        if (source != null) {
            if (source.isArray()) {
                for (JsonNode report : source) {
                    reportDateTime = parseReport(report, forecasts, reportDateTime);
                }
            } else if (source.isObject()) {
                reportDateTime = parseReport(source, forecasts, reportDateTime);
            }
        }

        forecasts.sort(Comparator.comparing(PrecipitationForecast::startDateTime));
        return new PrecipitationForecastData(TARGET_AREA_CODE, reportDateTime, forecasts);
    }

    private OffsetDateTime parseReport(JsonNode report, List<PrecipitationForecast> forecasts,
            OffsetDateTime currentReportDateTime) {
        if (report == null || !report.isObject()) return currentReportDateTime;
        JsonNode timeSeriesList = report.path("timeSeries");
        if (!timeSeriesList.isArray()) return currentReportDateTime;

        OffsetDateTime reportDateTime = currentReportDateTime;
        for (JsonNode timeSeries : timeSeriesList) {
            JsonNode timeDefines = timeSeries.path("timeDefines");
            JsonNode areas = timeSeries.path("areas");
            if (!timeDefines.isArray() || !areas.isArray()) continue;

            for (JsonNode area : areas) {
                if (!TARGET_AREA_CODE.equals(area.path("area").path("code").asText())) continue;
                JsonNode pops = area.path("pops");
                if (!pops.isArray()) continue;

                OffsetDateTime parsedReportDateTime = parseDateTime(report.path("reportDatetime").asText());
                if (parsedReportDateTime != null) reportDateTime = parsedReportDateTime;

                for (int i = 0; i < timeDefines.size(); i++) {
                    OffsetDateTime start = parseDateTime(timeDefines.path(i).asText());
                    if (start == null) continue;
                    Integer probability = i < pops.size() ? parseProbability(pops.path(i)) : null;
                    forecasts.add(new PrecipitationForecast(start, start.plusHours(6), probability));
                }
            }
        }
        return reportDateTime;
    }

    private Integer parseProbability(JsonNode value) {
        if (value == null || value.isMissingNode() || value.isNull()) return null;
        String text = value.isNumber() || value.isString() ? value.asText().trim() : "";
        if (text.isEmpty()) return null;
        try {
            int probability = Integer.parseInt(text);
            return probability >= 0 && probability <= 100 ? probability : null;
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private OffsetDateTime parseDateTime(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return OffsetDateTime.parse(value).atZoneSameInstant(JAPAN_ZONE).toOffsetDateTime();
        } catch (DateTimeParseException exception) {
            return null;
        }
    }
}
