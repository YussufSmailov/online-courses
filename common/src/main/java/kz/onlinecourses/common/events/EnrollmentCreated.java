package kz.onlinecourses.common.events;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record EnrollmentCreated(
        UUID eventId,
        Instant occurredAt,
        Long enrollmentId,
        Long studentId,
        Long courseId,
        BigDecimal price
) {
}
