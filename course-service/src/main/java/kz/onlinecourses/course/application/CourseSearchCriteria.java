package kz.onlinecourses.course.application;

import java.math.BigDecimal;
import kz.onlinecourses.course.domain.CourseStatus;

/**
 * Filters of the catalog search. Every field is optional (null = do not filter),
 * except status: when it is null the service shows only PUBLISHED courses.
 */
public record CourseSearchCriteria(
        String category,
        BigDecimal maxPrice,
        CourseStatus status) {
}
