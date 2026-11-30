package com.example.todoapp.api;

import com.example.todoapp.Todo;
import com.example.todoapp.TodoService;
import java.time.LocalDate;
import java.nio.charset.StandardCharsets;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
public class TodoApiController {

    private final TodoService todoService;

    public TodoApiController(TodoService todoService) {
        this.todoService = todoService;
    }

    @GetMapping("/api/todos")
    public List<TodoDto> getTodos(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String order,
            @RequestParam(required = false) String sortBy,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(required = false) Integer priority,
            @RequestParam(required = false) String amountType,
            @RequestParam(required = false) Long minAmount,
            @RequestParam(required = false) Long maxAmount,
            @RequestParam(name = "showCompleted", defaultValue = "false") boolean showCompleted) {
        List<Todo> todos = todoService.search(keyword, category, order,
                sortBy == null ? "dueDate" : sortBy, from, to,
                priority, amountType == null ? "actual" : amountType, minAmount, maxAmount, showCompleted);
        return todos.stream().map(TodoDto::from).collect(Collectors.toList());
    }

    @GetMapping(value = "/api/todos.csv", produces = "text/csv; charset=UTF-8")
    public ResponseEntity<byte[]> exportTodosCsv(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String order,
            @RequestParam(required = false) String sortBy,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(required = false) Integer priority,
            @RequestParam(required = false) String amountType,
            @RequestParam(required = false) Long minAmount,
            @RequestParam(required = false) Long maxAmount,
            @RequestParam(name = "showCompleted", defaultValue = "false") boolean showCompleted) {
        List<Todo> todos = todoService.search(keyword, category, order == null ? "asc" : order,
                sortBy == null ? "dueDate" : sortBy, from, to,
                priority, amountType == null ? "actual" : amountType, minAmount, maxAmount, showCompleted);

        StringBuilder csv = new StringBuilder("\uFEFF");
        appendCsvRow(csv, "やること", "メモ", "ジャンル", "優先度", "期限", "予算額", "支出額", "状態");
        for (Todo todo : todos) {
            String title = todo.getTitle() + (Boolean.TRUE.equals(todo.getPinned()) ? "📌" : "");
            String dueDate = todo.getDueDate() == null ? "" : todo.getDueDate().toString();
            String budget = todo.getBudgetAmount() == null ? "—" : String.format("%,d円", todo.getBudgetAmount());
            String actual = todo.getActualAmount() == null ? "—" : String.format("%,d円", todo.getActualAmount());
            String status = Boolean.TRUE.equals(todo.getCompleted()) ? "完了" : "未完了";
            if (todo.getCompletedAt() != null) {
                status += "（" + todo.getCompletedAt().toLocalDate() + "）";
            }
            appendCsvRow(csv, title, todo.getDetail(), todo.getCategory(), priorityLabel(todo.getPriority()), dueDate,
                    budget, actual, status);
        }

        byte[] body = csv.toString().getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"todos.csv\"")
                .body(body);
    }

    private void appendCsvRow(StringBuilder csv, String... values) {
        for (int i = 0; i < values.length; i++) {
            if (i > 0) csv.append(',');
            String value = values[i] == null ? "" : values[i];
            String trimmed = value.stripLeading();
            if (trimmed.startsWith("=") || trimmed.startsWith("+")
                    || trimmed.startsWith("-") || trimmed.startsWith("@")) {
                value = "'" + value;
            }
            csv.append('"').append(value.replace("\"", "\"\"")).append('"');
        }
        csv.append("\r\n");
    }

    private String priorityLabel(Integer priority) {
        if (priority == null) return "";
        return switch (priority) {
            case 1 -> "高";
            case 2 -> "中";
            default -> "低";
        };
    }

    @GetMapping("/api/todos/{id}")
    public ResponseEntity<TodoDto> getTodo(@PathVariable Long id) {
        Todo todo = todoService.findById(id);
        if (todo == null) return ResponseEntity.notFound().build();
        return ResponseEntity.ok(TodoDto.from(todo));
    }

    @PostMapping("/api/todos")
    public ResponseEntity<TodoDto> createTodo(@Valid @RequestBody TodoRequest request) {
        Todo todo = request.toTodo();
        if (todo.getCompleted() == null) todo.setCompleted(false);
        todoService.create(todo);
        Todo createdTodo = todoService.findById(todo.getId());
        return ResponseEntity
                .created(ServletUriComponentsBuilder.fromCurrentContextPath()
                        .path("/api/todos/{id}").buildAndExpand(todo.getId()).toUri())
                .body(TodoDto.from(createdTodo));
    }

    @PutMapping("/api/todos/{id}")
    public ResponseEntity<TodoDto> updateTodo(@PathVariable Long id, @Valid @RequestBody TodoRequest request) {
        if (todoService.findById(id) == null) return ResponseEntity.notFound().build();
        Todo todo = request.toTodo();
        todo.setId(id);
        todoService.update(todo);
        return ResponseEntity.ok(TodoDto.from(todoService.findById(id)));
    }

    @DeleteMapping("/api/todos/{id}")
    public ResponseEntity<Void> deleteTodo(@PathVariable Long id) {
        if (todoService.findById(id) == null) return ResponseEntity.notFound().build();
        todoService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ValidationErrorResponse> handleValidationError(
            MethodArgumentNotValidException exception, HttpServletRequest request) {
        List<ValidationFieldError> errors = exception.getBindingResult().getFieldErrors().stream()
                .map(error -> new ValidationFieldError(error.getField(), error.getDefaultMessage()))
                .collect(Collectors.toList());
        return ResponseEntity.badRequest().body(new ValidationErrorResponse(
                "about:blank", "Bad Request", 400, "入力に誤りがあります", request.getRequestURI(), errors));
    }

    @ExceptionHandler(org.springframework.http.converter.HttpMessageNotReadableException.class)
    public ResponseEntity<ValidationErrorResponse> handleInvalidRequestBody(HttpServletRequest request) {
        return ResponseEntity.badRequest().body(new ValidationErrorResponse(
                "about:blank", "Bad Request", 400, "入力に誤りがあります", request.getRequestURI(), new ArrayList<>()));
    }

    public record ValidationErrorResponse(String type, String title, int status, String detail,
                                          String instance, List<ValidationFieldError> errors) {}

    public record ValidationFieldError(String field, String message) {}
}
