package com.example.todoapp.api;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class WeatherDetailController {

    private final WeatherDetailService weatherDetailService;

    public WeatherDetailController(WeatherDetailService weatherDetailService) {
        this.weatherDetailService = weatherDetailService;
    }

    @GetMapping("/api/weather/detail")
    public WeatherDetailResponse getWeatherDetail() {
        return weatherDetailService.getCurrentAndNextDay();
    }
}
