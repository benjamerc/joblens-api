package com.joblens.infrastructure.web;

import org.springframework.data.domain.Page;

import java.util.List;

/**
 * One page of a paginated listing. {@code page} is 0-based; {@code size} is the requested page size,
 * so the last page can hold fewer elements. {@code totalElements} and {@code totalPages} count
 * the whole listing, not only this page.
 */
public record PageResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages
) {

    public static <T> PageResponse<T> from(Page<T> page) {
        return new PageResponse<>(page.getContent(), page.getNumber(), page.getSize(), page.getTotalElements(),
                page.getTotalPages());
    }
}
