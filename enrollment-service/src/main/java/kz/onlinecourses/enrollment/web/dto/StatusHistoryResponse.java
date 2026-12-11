package kz.onlinecourses.enrollment.web.dto;

import java.time.Instant;
import kz.onlinecourses.enrollment.domain.EnrollmentStatus;

public record StatusHistoryResponse(
        EnrollmentStatus status,
        Instant changedAt,
        String reason) {
}
