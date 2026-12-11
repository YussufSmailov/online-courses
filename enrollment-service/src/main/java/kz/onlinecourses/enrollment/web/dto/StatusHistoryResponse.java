package kz.onlinecourses.enrollment.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import kz.onlinecourses.enrollment.domain.EnrollmentStatus;

public record StatusHistoryResponse(
        @Schema(example = "CANCELLED") EnrollmentStatus status,
        @Schema(example = "2026-11-02T12:30:00Z") Instant changedAt,
        @Schema(example = "Chose a later start date") String reason) {
}
