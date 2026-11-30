package com.example.todoapp.api;

import java.time.OffsetDateTime;
import java.util.List;

/** 発表情報と、日時順に統合した地域時系列予報です。 */
public record TimeSeriesWeatherForecast(
        String firstAreaCode,
        String publishingOffice,
        OffsetDateTime reportDateTime,
        String pointNameJP,
        List<ThreeHourlyWeatherForecast> forecasts) {

    public TimeSeriesWeatherForecast {
        forecasts = List.copyOf(forecasts);
    }
}
