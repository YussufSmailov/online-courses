package kz.onlinecourses.course.web.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** Body of POST /api/v1/courses/{id}/lessons. No position: the course puts the lesson at the end. */
public record LessonRequest(
        @NotBlank @Size(max = 200) String title,
        @NotNull @Positive @Max(600) Integer durationMinutes) {
}
