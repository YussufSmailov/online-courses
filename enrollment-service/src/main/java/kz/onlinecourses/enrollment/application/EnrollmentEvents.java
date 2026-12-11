package kz.onlinecourses.enrollment.application;

import java.time.Instant;
import java.util.UUID;
import kz.onlinecourses.common.events.EnrollmentCancelled;
import kz.onlinecourses.common.events.EnrollmentCompleted;
import kz.onlinecourses.common.events.EnrollmentCreated;
import kz.onlinecourses.common.events.PaymentRequested;
import kz.onlinecourses.enrollment.domain.Enrollment;

final class EnrollmentEvents {

    private EnrollmentEvents() {
    }

    static IntegrationEvent created(Enrollment enrollment) {
        return new IntegrationEvent(enrollment.getId(), new EnrollmentCreated(
                UUID.randomUUID(),
                Instant.now(),
                enrollment.getId(),
                enrollment.getStudentId(),
                enrollment.getCourseId(),
                enrollment.getPrice().amount()));
    }

    static IntegrationEvent paymentRequested(Enrollment enrollment) {
        return new IntegrationEvent(enrollment.getId(), new PaymentRequested(
                UUID.randomUUID(),
                Instant.now(),
                enrollment.getId(),
                enrollment.getStudentId(),
                enrollment.getPrice().amount(),
                enrollment.getPaymentMethod()));
    }

    static IntegrationEvent cancelled(Enrollment enrollment, String reason) {
        return new IntegrationEvent(enrollment.getId(), new EnrollmentCancelled(
                UUID.randomUUID(),
                Instant.now(),
                enrollment.getId(),
                enrollment.getCourseId(),
                reason));
    }

    static IntegrationEvent completed(Enrollment enrollment) {
        return new IntegrationEvent(enrollment.getId(), new EnrollmentCompleted(
                UUID.randomUUID(),
                Instant.now(),
                enrollment.getId(),
                enrollment.getStudentId(),
                enrollment.getCourseId()));
    }
}
