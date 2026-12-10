package kz.onlinecourses.enrollment.web.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * POST /api/v1/enrollments. Only the course: the student comes from the caller (X-User-Id, later
 * the JWT), and the price comes from course-service. The client never sends who it is or what it pays.
 */
public record EnrollRequest(@NotNull @Positive Long courseId) {
}
