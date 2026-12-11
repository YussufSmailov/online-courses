package kz.onlinecourses.course.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import kz.onlinecourses.course.domain.CourseStatus;

public record CourseResponse(
        @Schema(example = "3") Long id,
        @Schema(example = "SQL for Analysts") String title,
        @Schema(example = "SELECT, JOIN, GROUP BY and window functions on real data.") String description,
        @Schema(example = "data") String category,
        @Schema(example = "2") Long teacherId,
        MoneyDto price,
        @Schema(example = "20") int capacity,
        @Schema(example = "0") int reservedSeats,
        @Schema(example = "20") int availableSeats,
        @Schema(example = "PUBLISHED") CourseStatus status,
        List<LessonResponse> lessons) {
}
