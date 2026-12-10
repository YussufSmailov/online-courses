package kz.onlinecourses.enrollment.web.dto;

import java.time.Instant;
import kz.onlinecourses.enrollment.domain.EnrollmentStatus;

/** One step of GET /api/v1/enrollments/{id}/history. reason is null when there is none. */
public record StatusHistoryResponse(
        EnrollmentStatus status,
        Instant changedAt,
        String reason) {
}
