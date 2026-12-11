package kz.onlinecourses.payment.web.dto;

import java.time.Instant;
import kz.onlinecourses.payment.domain.PaymentStatus;

public record PaymentStatusHistoryResponse(
        PaymentStatus status,
        Instant changedAt,
        String reason) {
}
