package com.example.datingsite.service;

import java.util.List;
import java.util.function.Function;

/**
 * Одна сторінка результатів вибірки.
 *
 * @param content       елементи поточної сторінки
 * @param page          номер сторінки (з 0)
 * @param size          розмір сторінки
 * @param totalElements загальна кількість елементів, що відповідають фільтру
 * @param totalPages    загальна кількість сторінок
 */
public record PagedResult<T>(List<T> content, int page, int size, long totalElements, int totalPages) {

    /**
     * Сторінка, вибрана на рівні БД (LIMIT/OFFSET).
     *
     * @param content       елементи сторінки
     * @param totalElements загальна кількість записів, що відповідають фільтру (SELECT COUNT(*))
     */
    public static <T> PagedResult<T> of(List<T> content, int page, int size, long totalElements) {
        int totalPages = (int) Math.ceil((double) totalElements / size);
        return new PagedResult<>(List.copyOf(content), page, size, totalElements, totalPages);
    }

    public <R> PagedResult<R> map(Function<T, R> mapper) {
        return new PagedResult<>(content.stream().map(mapper).toList(), page, size, totalElements, totalPages);
    }
}
