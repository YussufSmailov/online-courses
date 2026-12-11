package kz.onlinecourses.course.web.dto;

import kz.onlinecourses.course.domain.CourseStatus;

public record CourseSummaryResponse(
        Long id,
        String title,
        String category,
        Long teacherId,
        MoneyDto price,
        int availableSeats,
        CourseStatus status) {
}
