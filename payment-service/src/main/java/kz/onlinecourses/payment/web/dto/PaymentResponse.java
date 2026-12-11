package kz.onlinecourses.payment.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import kz.onlinecourses.payment.domain.PaymentStatus;

public record PaymentResponse(
        @Schema(example = "1") Long id,
        @Schema(example = "3") Long enrollmentId,
        @Schema(example = "1") Long studentId,
        @Schema(example = "18000.00") BigDecimal amount,
        @Schema(example = "KZT") String currency,
        @Schema(example = "CARD") String method,
        @Schema(example = "SUCCEEDED") PaymentStatus status,
        @Schema(example = "Card declined") String failureReason,
        @Schema(example = "2026-10-01T08:00:03Z") Instant createdAt) {
}
