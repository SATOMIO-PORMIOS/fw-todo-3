package com.example.todoapp.api;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.example.todoapp.mcp.WeatherTools;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

class WeatherDetailBeanConfigurationTest {

    @Test
    void createsDetailServiceAndControllerWithSpringDependencyInjection() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.register(
                    WeatherDetailController.class,
                    WeatherDetailService.class,
                    TimeSeriesWeatherClient.class,
                    TimeSeriesWeatherParser.class,
                    JmaForecastClient.class,
                    PrecipitationForecastParser.class,
                    WeatherTools.class);

            context.refresh();

            assertNotNull(context.getBean(WeatherDetailService.class));
            assertNotNull(context.getBean(WeatherDetailController.class));
            assertNotNull(context.getBean(TimeSeriesWeatherClient.class));
            assertNotNull(context.getBean(TimeSeriesWeatherParser.class));
            assertNotNull(context.getBean(JmaForecastClient.class));
            assertNotNull(context.getBean(PrecipitationForecastParser.class));
            assertNotNull(context.getBean(WeatherTools.class));
        }
    }
}
