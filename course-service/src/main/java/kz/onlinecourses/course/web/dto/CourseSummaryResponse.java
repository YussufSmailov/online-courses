package kz.onlinecourses.course.web.dto;

import kz.onlinecourses.course.domain.CourseStatus;

/** A course in the catalog list. No lessons: loading them for every row would be N+1. */
public record CourseSummaryResponse(
        Long id,
        String title,
        String category,
        Long teacherId,
        MoneyDto price,
        int availableSeats,
        CourseStatus status) {
}
