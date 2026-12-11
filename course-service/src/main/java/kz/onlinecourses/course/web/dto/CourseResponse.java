package kz.onlinecourses.course.web.dto;

import java.util.List;
import kz.onlinecourses.course.domain.CourseStatus;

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
