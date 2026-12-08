package kz.onlinecourses.common.events;

import java.time.Instant;
import java.util.UUID;

public record SeatRejected(
        UUID eventId,
        Instant occurredAt,
        Long enrollmentId,
        Long courseId,
        String reason
) {
}
