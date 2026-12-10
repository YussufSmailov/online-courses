package kz.onlinecourses.course.web.dto;

public record LessonResponse(
        Long id,
        String title,
        int position,
        int durationMinutes) {
}
