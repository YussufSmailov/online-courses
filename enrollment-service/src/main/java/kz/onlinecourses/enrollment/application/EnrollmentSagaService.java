package kz.onlinecourses.enrollment.application;

import kz.onlinecourses.common.error.NotFoundException;
import kz.onlinecourses.enrollment.domain.Enrollment;
import kz.onlinecourses.enrollment.domain.EnrollmentStatus;
import kz.onlinecourses.enrollment.persistence.EnrollmentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EnrollmentSagaService {

    private static final Logger log = LoggerFactory.getLogger(EnrollmentSagaService.class);

    private final EnrollmentRepository enrollments;
    private final SeatReservedHandler seatReservedHandler;
    private final ApplicationEventPublisher events;
    private final EnrollmentMetrics metrics;

    public EnrollmentSagaService(EnrollmentRepository enrollments, SeatReservedHandler seatReservedHandler,
                                 ApplicationEventPublisher events, EnrollmentMetrics metrics) {
        this.enrollments = enrollments;
        this.seatReservedHandler = seatReservedHandler;
        this.events = events;
        this.metrics = metrics;
    }

    @Transactional
    public void onSeatReserved(Long enrollmentId) {
        Enrollment enrollment = load(enrollmentId);
        if (!isIn(enrollment, EnrollmentStatus.PENDING, "SeatReserved")) {
            return;
        }
        seatReservedHandler.onSeatReserved(enrollment);
    }

    @Transactional
    public void onSeatRejected(Long enrollmentId, String reason) {
        Enrollment enrollment = load(enrollmentId);
        if (!isIn(enrollment, EnrollmentStatus.PENDING, "SeatRejected")) {
            return;
        }
        enrollment.cancel("Seat rejected: " + reason);
        metrics.enrollmentCancelled(EnrollmentMetrics.CancelReason.SEAT_REJECTED);
    }

    @Transactional
    public void onPaymentSucceeded(Long enrollmentId) {
        Enrollment enrollment = load(enrollmentId);
        if (!isIn(enrollment, EnrollmentStatus.AWAITING_PAYMENT, "PaymentSucceeded")) {
            return;
        }
        enrollment.confirm();
    }

    @Transactional
    public void onPaymentFailed(Long enrollmentId, String reason) {
        Enrollment enrollment = load(enrollmentId);
        if (!isIn(enrollment, EnrollmentStatus.AWAITING_PAYMENT, "PaymentFailed")) {
            return;
        }
        String cancelReason = "Payment failed: " + reason;
        enrollment.cancel(cancelReason);
        events.publishEvent(EnrollmentEvents.cancelled(enrollment, cancelReason));
        metrics.enrollmentCancelled(EnrollmentMetrics.CancelReason.PAYMENT_FAILED);
    }

    private Enrollment load(Long enrollmentId) {
        return enrollments.findById(enrollmentId)
                .orElseThrow(() -> NotFoundException.of("Enrollment", enrollmentId));
    }

    private static boolean isIn(Enrollment enrollment, EnrollmentStatus expected, String event) {
        if (enrollment.getStatus() == expected) {
            return true;
        }
        log.info("Ignoring {} for enrollment {}: status is {}, expected {}",
                event, enrollment.getId(), enrollment.getStatus(), expected);
        return false;
    }
}
