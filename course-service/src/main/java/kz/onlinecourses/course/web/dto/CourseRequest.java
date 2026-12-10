package kz.onlinecourses.course.web.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Body of POST /api/v1/courses and PUT /api/v1/courses/{id}.
 * No teacherId here: the author is the caller (X-User-Id header), never a field the client fills.
 * Sizes match the columns in V1__init.sql.
 */
public record CourseRequest(
        @NotBlank @Size(max = 200) String title,
        @Size(max = 5000) String description,
        @NotBlank @Size(max = 100) String category,
        @NotNull @Valid MoneyDto price,
        @NotNull @Positive @Max(10_000) Integer capacity) {
}
