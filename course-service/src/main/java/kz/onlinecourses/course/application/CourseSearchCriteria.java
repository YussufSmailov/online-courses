package kz.onlinecourses.course.application;

import java.math.BigDecimal;
import kz.onlinecourses.course.domain.CourseStatus;

public record CourseSearchCriteria(
        String category,
        BigDecimal maxPrice,
        CourseStatus status) {
}
