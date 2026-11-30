package com.example.todoapp;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import java.math.BigInteger;
import java.time.LocalDate;
import org.springframework.validation.BindingResult;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;

@Controller
public class HomeController {

    private final TodoService todoService;

    public HomeController(TodoService todoService) {
        this.todoService = todoService;
    }

    @GetMapping("/")
    public String index(Model model) {
        model.addAttribute("title", "やること管理");
        return "index";
    }

    @GetMapping("/todos")
    public String todos(@RequestParam(name = "keyword", defaultValue = "") String keyword,
                        @RequestParam(name = "category", defaultValue = "") String category,
                        @RequestParam(name = "order", defaultValue = "asc") String order,
                        @RequestParam(name = "sortBy", defaultValue = "dueDate") String sortBy,
                        @RequestParam(name = "from", required = false) LocalDate from,
                        @RequestParam(name = "to", required = false) LocalDate to,
                        @RequestParam(name = "priority", required = false) Integer priority,
                        @RequestParam(name = "amountType", defaultValue = "actual") String amountType,
                        @RequestParam(name = "minAmount", required = false) Long minAmount,
                        @RequestParam(name = "maxAmount", required = false) Long maxAmount,
                        @RequestParam(name = "showCompleted", defaultValue = "false") boolean showCompleted,
                        @RequestParam(name = "trash", defaultValue = "0") int trash,
                        @RequestParam(name = "page", defaultValue = "1") int requestedPage,
                        Model model) {
        if (trash == 1) {
            model.addAttribute("todos", todoService.findDeleted());
            return "trash";
        }
        int pageSize = 10;
        long totalResults = todoService.countSearch(keyword, category, from, to, priority,
                amountType, minAmount, maxAmount, showCompleted);
        int totalPages = Math.max(1, (int) ((totalResults + pageSize - 1) / pageSize));
        int page = Math.min(Math.max(requestedPage, 1), totalPages);
        List<Todo> todos = todoService.searchPage(keyword, category, order, sortBy, from, to,
                priority, amountType, minAmount, maxAmount, showCompleted,
                pageSize, (page - 1) * pageSize);
        model.addAttribute("todos", todos);
        model.addAttribute("page", page);
        model.addAttribute("totalPages", totalPages);
        model.addAttribute("keyword", keyword);
        model.addAttribute("category", category);
        model.addAttribute("order", order);
        model.addAttribute("sortBy", sortBy);
        model.addAttribute("from", from);
        model.addAttribute("to", to);
        model.addAttribute("priority", priority);
        model.addAttribute("amountType", amountType);
        model.addAttribute("minAmount", minAmount);
        model.addAttribute("maxAmount", maxAmount);
        model.addAttribute("showCompleted", showCompleted);
        model.addAttribute("advancedFiltersActive", !keyword.isBlank() || from != null || to != null
                || priority != null || minAmount != null || maxAmount != null);
        model.addAttribute("budgetTotal", todos.stream()
                .map(todo -> todo.getBudgetAmount() == null ? 0L : todo.getBudgetAmount())
                .map(BigInteger::valueOf)
                .reduce(BigInteger.ZERO, BigInteger::add));
        model.addAttribute("actualTotal", todos.stream()
                .map(todo -> todo.getActualAmount() == null ? 0L : todo.getActualAmount())
                .map(BigInteger::valueOf)
                .reduce(BigInteger.ZERO, BigInteger::add));
        return "todos";
    }

    @GetMapping("/todos/{id}")
    public String todoDetail(@PathVariable Long id, Model model, RedirectAttributes redirectAttributes) {
        Todo todo = todoService.findById(id);
        if (todo == null) {
            redirectAttributes.addFlashAttribute("message", "見つかりませんでした");
            return "redirect:/todos";
        }
        model.addAttribute("todo", todo);
        return "todo-detail";
    }

    @GetMapping("/todos/new")
    public String createForm(Model model) {
        model.addAttribute("todo", new Todo());
        return "create";
    }

    @PostMapping("/todos/confirm")
    public String confirmCreate(@Valid @ModelAttribute Todo todo, BindingResult bindingResult, Model model) {
        if (bindingResult.hasErrors()) {
            return "create";
        }
        model.addAttribute("todo", todo);
        return "create-confirm";
    }

    @PostMapping("/todos/new")
    public String rewriteCreate(@ModelAttribute Todo todo, Model model) {
        model.addAttribute("todo", todo);
        return "create";
    }

    @PostMapping("/todos")
    public String saveTodo(@ModelAttribute Todo todo, RedirectAttributes redirectAttributes) {
        todoService.create(todo);
        redirectAttributes.addFlashAttribute("message", "登録しました");
        return "redirect:/todos";
    }

    @GetMapping("/todos/{id}/edit")
    public String editForm(@PathVariable Long id, Model model, RedirectAttributes redirectAttributes) {
        Todo todo = todoService.findById(id);
        if (todo == null) {
            redirectAttributes.addFlashAttribute("message", "見つかりませんでした");
            return "redirect:/todos";
        }
        model.addAttribute("todo", todo);
        return "edit";
    }

    @PostMapping("/todos/{id}/confirm")
    public String confirmEdit(@PathVariable Long id, @Valid @ModelAttribute Todo todo, BindingResult bindingResult, Model model) {
        todo.setId(id);
        if (bindingResult.hasErrors()) {
            model.addAttribute("todo", todo);
            return "edit";
        }
        model.addAttribute("todo", todo);
        return "edit-confirm";
    }

    @PostMapping("/todos/{id}/edit")
    public String rewriteEdit(@PathVariable Long id, @ModelAttribute Todo todo, Model model) {
        todo.setId(id);
        model.addAttribute("todo", todo);
        return "edit";
    }

    @PostMapping("/todos/{id}")
    public String updateTodo(@PathVariable Long id, @ModelAttribute Todo todo, RedirectAttributes redirectAttributes) {
        todo.setId(id);
        todoService.update(todo);
        redirectAttributes.addFlashAttribute("message", "保存しました");
        return "redirect:/todos";
    }

    @GetMapping("/todos/{id}/delete")
    public String deleteConfirm(@PathVariable Long id, Model model, RedirectAttributes redirectAttributes) {
        Todo todo = todoService.findById(id);
        if (todo == null) {
            redirectAttributes.addFlashAttribute("message", "見つかりませんでした");
            return "redirect:/todos";
        }
        model.addAttribute("todo", todo);
        return "delete";
    }

    @PostMapping("/todos/{id}/delete")
    public String deleteTodo(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        if (todoService.delete(id) == 0) {
            redirectAttributes.addFlashAttribute("message", "見つかりませんでした");
            return "redirect:/todos";
        }
        redirectAttributes.addFlashAttribute("message", "削除しました");
        return "redirect:/todos";
    }

    @PostMapping("/todos/{id}/restore")
    public String restoreTodo(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        if (todoService.restore(id) == 0) {
            redirectAttributes.addFlashAttribute("message", "見つかりませんでした");
        } else {
            redirectAttributes.addFlashAttribute("message", "戻しました");
        }
        return "redirect:/todos?trash=1";
    }

    @PostMapping("/todos/{id}/pin")
    public String updatePinned(@PathVariable Long id,
                               @RequestParam boolean pinned,
                               @RequestParam Map<String, String> queryParams,
                               RedirectAttributes redirectAttributes) {
        todoService.updatePinned(id, pinned);
        for (String name : List.of("keyword", "category", "order", "sortBy", "from", "to",
                "priority", "amountType", "minAmount", "maxAmount", "showCompleted", "page")) {
            String value = queryParams.get(name);
            if (value != null) redirectAttributes.addAttribute(name, value);
        }
        return "redirect:/todos";
    }
}
