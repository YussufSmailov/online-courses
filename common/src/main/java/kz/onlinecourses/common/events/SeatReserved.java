package kz.onlinecourses.common.events;

import java.time.Instant;
import java.util.UUID;

public record SeatReserved(
        UUID eventId,
        Instant occurredAt,
        Long enrollmentId,
        Long courseId
) {
}
