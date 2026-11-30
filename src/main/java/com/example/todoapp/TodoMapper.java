package com.example.todoapp;

import java.util.List;
import java.time.LocalDate;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface TodoMapper {
    List<Todo> search(@Param("keyword") String keyword, @Param("category") String category,
                      @Param("order") String order, @Param("sortBy") String sortBy,
                      @Param("from") LocalDate from, @Param("to") LocalDate to,
                      @Param("priority") Integer priority,
                      @Param("amountType") String amountType,
                      @Param("minAmount") Long minAmount,
                      @Param("maxAmount") Long maxAmount,
                      @Param("showCompleted") boolean showCompleted);
    List<Todo> searchForSummary(@Param("from") LocalDate from, @Param("to") LocalDate to);
    List<Todo> searchPage(@Param("keyword") String keyword, @Param("category") String category,
                          @Param("order") String order, @Param("sortBy") String sortBy,
                          @Param("from") LocalDate from, @Param("to") LocalDate to,
                          @Param("priority") Integer priority, @Param("amountType") String amountType,
                          @Param("minAmount") Long minAmount, @Param("maxAmount") Long maxAmount,
                          @Param("showCompleted") boolean showCompleted,
                          @Param("limit") int limit, @Param("offset") int offset);
    long countSearch(@Param("keyword") String keyword, @Param("category") String category,
                     @Param("from") LocalDate from, @Param("to") LocalDate to,
                     @Param("priority") Integer priority, @Param("amountType") String amountType,
                     @Param("minAmount") Long minAmount, @Param("maxAmount") Long maxAmount,
                     @Param("showCompleted") boolean showCompleted);
    Todo findById(Long id);
    List<Todo> findDeleted();
    int insert(Todo todo);
    int update(Todo todo);
    int deleteById(Long id);
    int restoreById(Long id);
    int updatePinned(@Param("id") Long id, @Param("pinned") boolean pinned);
}
