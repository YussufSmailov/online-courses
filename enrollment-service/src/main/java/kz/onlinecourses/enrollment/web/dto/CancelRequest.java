package kz.onlinecourses.enrollment.web.dto;

import jakarta.validation.constraints.Size;
import kz.onlinecourses.enrollment.domain.Enrollment;

/** POST /api/v1/enrollments/{id}/cancel. The body is optional; reason goes into the history. */
public record CancelRequest(@Size(max = Enrollment.MAX_REASON_LENGTH) String reason) {
}
