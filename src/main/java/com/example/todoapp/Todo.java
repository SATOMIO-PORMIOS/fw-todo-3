package com.example.todoapp;

import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

@Data
public class Todo {
    private Long id;
    @NotBlank(message = "やることを入力してください")
    @Size(max = 255, message = "やることは255文字以内で入力してください")
    private String title;
    @Size(max = 255, message = "メモは255文字以内で入力してください")
    private String detail;
    @NotBlank(message = "ジャンルを選んでください")
    private String category;
    @NotNull(message = "優先度を選んでください")
    private Integer priority;
    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate dueDate;
    @PositiveOrZero(message = "予算額は0円以上で入力してください")
    private Long budgetAmount;
    @PositiveOrZero(message = "支出額は0円以上で入力してください")
    private Long actualAmount;
    private Boolean completed;
    private Boolean pinned;
    private LocalDateTime completedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private LocalDateTime deletedAt;
}
