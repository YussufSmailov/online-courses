package kz.onlinecourses.course.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record CourseRequest(
        @NotBlank @Size(max = 200) @Schema(example = "SQL for Analysts") String title,
        @Size(max = 5000) @Schema(example = "SELECT, JOIN, GROUP BY and window functions on real data.") String description,
        @NotBlank @Size(max = 100) @Schema(example = "data") String category,
        @NotNull @Valid MoneyDto price,
        @NotNull @Positive @Max(10_000) @Schema(example = "20") Integer capacity) {
}
