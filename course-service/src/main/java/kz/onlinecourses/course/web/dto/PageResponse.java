package kz.onlinecourses.course.web.dto;

import java.util.List;

/**
 * One page of a list. Our own type instead of Spring's Page: Page's JSON is not a stable
 * contract (Spring Data warns about serializing it), this one is.
 */
public record PageResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages) {
}
