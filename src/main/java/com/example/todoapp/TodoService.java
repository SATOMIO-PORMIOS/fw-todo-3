package com.example.todoapp;

import java.util.List;
import java.time.LocalDate;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@Slf4j
public class TodoService {

    private final TodoMapper todoMapper;

    public TodoService(TodoMapper todoMapper) {
        this.todoMapper = todoMapper;
    }

    public List<Todo> search(String keyword, String category, String order, LocalDate from, LocalDate to) {
        return search(keyword, category, order, "dueDate", from, to, null, null, null, null);
    }

    public List<Todo> search(String keyword, String category, String order, String sortBy, LocalDate from, LocalDate to,
                             Integer priority, Long minAmount, Long maxAmount) {
        return search(keyword, category, order, sortBy, from, to, priority, "actual", minAmount, maxAmount);
    }

    public List<Todo> search(String keyword, String category, String order, String sortBy, LocalDate from, LocalDate to,
                             Integer priority, String amountType, Long minAmount, Long maxAmount) {
        return search(keyword, category, order, sortBy, from, to, priority, amountType, minAmount, maxAmount, false);
    }

    public List<Todo> search(String keyword, String category, String order, String sortBy, LocalDate from, LocalDate to,
                             Integer priority, String amountType, Long minAmount, Long maxAmount, boolean showCompleted) {
        return todoMapper.search(keyword, category, order, sortBy, from, to, priority, amountType, minAmount, maxAmount, showCompleted);
    }

    public List<Todo> searchPage(String keyword, String category, String order, String sortBy,
                                 LocalDate from, LocalDate to, Integer priority, String amountType,
                                 Long minAmount, Long maxAmount, boolean showCompleted, int limit, int offset) {
        return todoMapper.searchPage(keyword, category, order, sortBy, from, to, priority,
                amountType, minAmount, maxAmount, showCompleted, limit, offset);
    }

    public long countSearch(String keyword, String category, LocalDate from, LocalDate to,
                            Integer priority, String amountType, Long minAmount, Long maxAmount,
                            boolean showCompleted) {
        return todoMapper.countSearch(keyword, category, from, to, priority, amountType,
                minAmount, maxAmount, showCompleted);
    }

    public List<Todo> search(String keyword, String category, String order) {
        return search(keyword, category, order, null, null);
    }

    public Todo findById(Long id) {
        return todoMapper.findById(id);
    }

    public List<Todo> findDeleted() {
        return todoMapper.findDeleted();
    }

    public List<Todo> searchForSummary(LocalDate from, LocalDate to) {
        return todoMapper.searchForSummary(from, to);
    }

    public int restore(Long id) {
        return todoMapper.restoreById(id);
    }

    public int updatePinned(Long id, boolean pinned) {
        return todoMapper.updatePinned(id, pinned);
    }

    public int create(Todo todo) {
        int result = todoMapper.insert(todo);
        log.info("操作=登録, id={}", todo.getId());
        return result;
    }

    public int update(Todo todo) {
        int result = todoMapper.update(todo);
        log.info("操作=編集, id={}", todo.getId());
        return result;
    }

    public int delete(Long id) {
        int result = todoMapper.deleteById(id);
        log.info("操作=削除, id={}", id);
        return result;
    }
}
