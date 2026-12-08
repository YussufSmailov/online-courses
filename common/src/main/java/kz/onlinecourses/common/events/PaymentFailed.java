package kz.onlinecourses.common.events;

import java.time.Instant;
import java.util.UUID;

public record PaymentFailed(
        UUID eventId,
        Instant occurredAt,
        Long enrollmentId,
        String reason
) {
}
