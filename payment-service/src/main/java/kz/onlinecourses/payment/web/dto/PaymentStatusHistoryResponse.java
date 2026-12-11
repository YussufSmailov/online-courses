package kz.onlinecourses.payment.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import kz.onlinecourses.payment.domain.PaymentStatus;

public record PaymentStatusHistoryResponse(
        @Schema(example = "SUCCEEDED") PaymentStatus status,
        @Schema(example = "2026-10-01T08:00:03Z") Instant changedAt,
        @Schema(example = "Card declined") String reason) {
}
