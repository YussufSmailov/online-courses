package kz.onlinecourses.course.web.dto;

import java.util.List;
import kz.onlinecourses.course.domain.CourseStatus;

/**
 * One course with its lessons: GET /api/v1/courses/{id} and the result of create / update / publish.
 * enrollment-service reads id, title, status and price from it; do not rename those fields.
 */
public record CourseResponse(
        Long id,
        String title,
        String description,
        String category,
        Long teacherId,
        MoneyDto price,
        int capacity,
        int reservedSeats,
        int availableSeats,
        CourseStatus status,
        List<LessonResponse> lessons) {
}
