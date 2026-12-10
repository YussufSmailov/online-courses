package kz.onlinecourses.enrollment.web.dto;

import java.time.Instant;
import kz.onlinecourses.enrollment.domain.EnrollmentStatus;

/** One enrollment, without its history (that is GET /{id}/history), so lists stay one query. */
public record EnrollmentResponse(
        Long id,
        Long studentId,
        Long courseId,
        MoneyDto price,
        String paymentMethod,
        EnrollmentStatus status,
        Instant createdAt) {
}
