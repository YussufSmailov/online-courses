package kz.onlinecourses.enrollment.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;
import kz.onlinecourses.common.events.EnrollmentCancelled;
import kz.onlinecourses.common.error.NotFoundException;
import kz.onlinecourses.enrollment.domain.Enrollment;
import kz.onlinecourses.enrollment.domain.EnrollmentStatus;
import kz.onlinecourses.enrollment.domain.Money;
import kz.onlinecourses.enrollment.persistence.EnrollmentRepository;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
class EnrollmentSagaServiceTest {

    private static final Long ENROLLMENT_ID = 100L;

    @Mock
    private EnrollmentRepository enrollments;

    @Mock
    private SeatReservedHandler seatReservedHandler;

    @Mock
    private ApplicationEventPublisher events;

    @Mock
    private EnrollmentMetrics metrics;

    @InjectMocks
    private EnrollmentSagaService saga;

    private Enrollment givenEnrollment() {
        Enrollment enrollment = Enrollment.create(1L, 10L, Money.of("25000", "KZT"));
        when(enrollments.findById(ENROLLMENT_ID)).thenReturn(Optional.of(enrollment));
        return enrollment;
    }

    @Nested
    class SeatReservedEvent {

        @Test
        void pendingEnrollmentGoesToTheNextStep() {
            Enrollment enrollment = givenEnrollment();

            saga.onSeatReserved(ENROLLMENT_ID);

            verify(seatReservedHandler).onSeatReserved(enrollment);
        }

        @Test
        void duplicateOrLateEventIsIgnored() {
            Enrollment enrollment = givenEnrollment();
            enrollment.confirm();

            saga.onSeatReserved(ENROLLMENT_ID);

            verifyNoInteractions(seatReservedHandler);
            assertThat(enrollment.getStatus()).isEqualTo(EnrollmentStatus.ACTIVE);
        }

        @Test
        void unknownEnrollmentIsAnError_soTheMessageGoesToDlt() {
            when(enrollments.findById(ENROLLMENT_ID)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> saga.onSeatReserved(ENROLLMENT_ID)).isInstanceOf(NotFoundException.class);
        }
    }

    @Nested
    class SeatRejectedEvent {

        @Test
        void pendingEnrollmentIsCancelledWithReason() {
            Enrollment enrollment = givenEnrollment();

            saga.onSeatRejected(ENROLLMENT_ID, "No seats left");

            assertThat(enrollment.getStatus()).isEqualTo(EnrollmentStatus.CANCELLED);
            assertThat(enrollment.getHistory().getLast().getReason()).isEqualTo("Seat rejected: No seats left");
            verifyNoInteractions(events);
            verify(metrics).enrollmentCancelled(EnrollmentMetrics.CancelReason.SEAT_REJECTED);
        }

        @Test
        void notPendingEnrollmentIsLeftAlone() {
            Enrollment enrollment = givenEnrollment();
            enrollment.cancel("Student cancelled first");

            saga.onSeatRejected(ENROLLMENT_ID, "No seats left");

            assertThat(enrollment.getHistory().getLast().getReason()).isEqualTo("Student cancelled first");
        }
    }

    @Nested
    class PaymentEvents {

        private Enrollment givenAwaitingPayment() {
            Enrollment enrollment = givenEnrollment();
            enrollment.awaitPayment();
            return enrollment;
        }

        @Test
        void paymentSucceededMakesEnrollmentActive() {
            Enrollment enrollment = givenAwaitingPayment();

            saga.onPaymentSucceeded(ENROLLMENT_ID);

            assertThat(enrollment.getStatus()).isEqualTo(EnrollmentStatus.ACTIVE);
        }

        @Test
        void paymentFailedCancelsAndReleasesSeat() {
            Enrollment enrollment = givenAwaitingPayment();

            saga.onPaymentFailed(ENROLLMENT_ID, "Card declined");

            assertThat(enrollment.getStatus()).isEqualTo(EnrollmentStatus.CANCELLED);
            ArgumentCaptor<IntegrationEvent> sent = ArgumentCaptor.forClass(IntegrationEvent.class);
            verify(events).publishEvent(sent.capture());
            assertThat(sent.getValue().enrollmentId()).isEqualTo(enrollment.getId());
            assertThat(sent.getValue().payload()).isInstanceOfSatisfying(EnrollmentCancelled.class,
                    cancelled -> assertThat(cancelled.reason()).isEqualTo("Payment failed: Card declined"));
            verify(metrics).enrollmentCancelled(EnrollmentMetrics.CancelReason.PAYMENT_FAILED);
        }

        @Test
        void paymentResultForEnrollmentNotWaitingForPaymentIsIgnored() {
            Enrollment enrollment = givenEnrollment();

            saga.onPaymentSucceeded(ENROLLMENT_ID);
            saga.onPaymentFailed(ENROLLMENT_ID, "late");

            assertThat(enrollment.getStatus()).isEqualTo(EnrollmentStatus.PENDING);
            verifyNoInteractions(events, metrics);
        }
    }
}
