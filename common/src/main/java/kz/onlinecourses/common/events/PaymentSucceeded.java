package kz.onlinecourses.common.events;

import java.time.Instant;
import java.util.UUID;

public record PaymentSucceeded(
        UUID eventId,
        Instant occurredAt,
        Long enrollmentId,
        Long paymentId
) {
}
