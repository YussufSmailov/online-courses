package kz.onlinecourses.enrollment.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import kz.onlinecourses.enrollment.domain.EnrollmentStatus;

public record EnrollmentResponse(
        @Schema(example = "3") Long id,
        @Schema(example = "1") Long studentId,
        @Schema(example = "3") Long courseId,
        MoneyDto price,
        @Schema(example = "CARD") String paymentMethod,
        @Schema(example = "COMPLETED") EnrollmentStatus status,
        @Schema(example = "2026-10-01T08:00:00Z") Instant createdAt) {
}
