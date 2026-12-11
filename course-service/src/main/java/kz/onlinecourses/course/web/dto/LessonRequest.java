package kz.onlinecourses.course.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record LessonRequest(
        @NotBlank @Size(max = 200) @Schema(example = "JOIN and GROUP BY") String title,
        @NotNull @Positive @Max(600) @Schema(example = "50") Integer durationMinutes) {
}
