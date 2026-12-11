package kz.onlinecourses.course.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record LessonResponse(
        @Schema(example = "7") Long id,
        @Schema(example = "JOIN and GROUP BY") String title,
        @Schema(example = "2") int position,
        @Schema(example = "50") int durationMinutes) {
}
