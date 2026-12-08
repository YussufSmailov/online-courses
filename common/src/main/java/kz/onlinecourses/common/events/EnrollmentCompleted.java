package kz.onlinecourses.common.events;

import java.time.Instant;
import java.util.UUID;

public record EnrollmentCompleted(
        UUID eventId,
        Instant occurredAt,
        Long enrollmentId,
        Long studentId,
        Long courseId
) {
}
