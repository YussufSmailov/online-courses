package kz.onlinecourses.payment.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import kz.onlinecourses.payment.domain.PaymentStatus;

public record PaymentResponse(
        Long id,
        Long enrollmentId,
        Long studentId,
        BigDecimal amount,
        String currency,
        String method,
        PaymentStatus status,
        String failureReason,
        Instant createdAt) {
}
