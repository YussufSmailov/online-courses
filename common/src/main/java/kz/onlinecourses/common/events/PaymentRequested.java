package kz.onlinecourses.common.events;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentRequested(
        UUID eventId,
        Instant occurredAt,
        Long enrollmentId,
        Long studentId,
        BigDecimal amount,
        String paymentMethod
) {
}
