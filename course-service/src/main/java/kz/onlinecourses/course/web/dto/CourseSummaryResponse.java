package kz.onlinecourses.course.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import kz.onlinecourses.course.domain.CourseStatus;

public record CourseSummaryResponse(
        @Schema(example = "3") Long id,
        @Schema(example = "SQL for Analysts") String title,
        @Schema(example = "data") String category,
        @Schema(example = "2") Long teacherId,
        MoneyDto price,
        @Schema(example = "20") int availableSeats,
        @Schema(example = "PUBLISHED") CourseStatus status) {
}
