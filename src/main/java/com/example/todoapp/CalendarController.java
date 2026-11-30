package com.example.todoapp;

import java.time.LocalDate;
import java.time.YearMonth;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class CalendarController {

    @GetMapping("/calendar")
    public String calendar(
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month,
            @RequestParam(required = false) Integer day,
            @RequestParam(defaultValue = "month") String view,
            @RequestParam(name = "showCompleted", defaultValue = "false") boolean showCompleted,
            Model model) {
        YearMonth displayedMonth = (year == null || month == null)
                ? YearMonth.now()
                : YearMonth.of(year, month);
        LocalDate selectedDate = day == null ? displayedMonth.atDay(1) : displayedMonth.atDay(day);
        boolean weekView = "week".equals(view);
        LocalDate firstDay = weekView
                ? selectedDate.minusDays(selectedDate.getDayOfWeek().getValue() % 7)
                : displayedMonth.atDay(1);
        LocalDate lastDay = weekView ? firstDay.plusDays(6) : displayedMonth.atEndOfMonth();

        model.addAttribute("year", displayedMonth.getYear());
        model.addAttribute("month", displayedMonth.getMonthValue());
        model.addAttribute("day", selectedDate.getDayOfMonth());
        model.addAttribute("showCompleted", showCompleted);
        model.addAttribute("view", weekView ? "week" : "month");
        model.addAttribute("weekView", weekView);
        model.addAttribute("firstDay", firstDay);
        model.addAttribute("lastDay", lastDay);
        model.addAttribute("previousMonth", displayedMonth.minusMonths(1));
        model.addAttribute("nextMonth", displayedMonth.plusMonths(1));
        model.addAttribute("previousWeek", firstDay.minusDays(7));
        model.addAttribute("nextWeek", firstDay.plusDays(7));
        model.addAttribute("weekStart", firstDay);
        model.addAttribute("weekEnd", lastDay);
        model.addAttribute("daysInMonth", displayedMonth.lengthOfMonth());
        model.addAttribute("leadingBlankDays", firstDay.getDayOfWeek().getValue() % 7);
        model.addAttribute("trailingBlankDays", (7 - (displayedMonth.lengthOfMonth() + firstDay.getDayOfWeek().getValue() % 7) % 7) % 7);
        return "calendar";
    }
}
