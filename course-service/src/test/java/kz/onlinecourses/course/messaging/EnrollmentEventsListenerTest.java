package kz.onlinecourses.course.messaging;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import kz.onlinecourses.common.events.EnrollmentCancelled;
import kz.onlinecourses.common.events.EnrollmentCompleted;
import kz.onlinecourses.common.events.EnrollmentCreated;
import kz.onlinecourses.course.application.SeatOutcome;
import kz.onlinecourses.course.application.SeatReservationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

@ExtendWith(MockitoExtension.class)
class EnrollmentEventsListenerTest {

    private static final Long ENROLLMENT_ID = 100L;
    private static final Long COURSE_ID = 7L;

    @Mock
    private SeatReservationService seats;

    @Mock
    private CourseEventsPublisher publisher;

    private EnrollmentEventsListener listener;

    @BeforeEach
    void setUp() {
        listener = new EnrollmentEventsListener(seats, publisher);
    }

    private static EnrollmentCreated created() {
        return new EnrollmentCreated(UUID.randomUUID(), Instant.now(), ENROLLMENT_ID, 1L, COURSE_ID, BigDecimal.TEN);
    }

    private static ObjectOptimisticLockingFailureException conflict() {
        return new ObjectOptimisticLockingFailureException("Course", COURSE_ID);
    }

    @Test
    void enrollmentCreatedReservesAndPublishesOutcome() {
        SeatOutcome outcome = SeatOutcome.reserved(ENROLLMENT_ID, COURSE_ID);
        when(seats.reserve(ENROLLMENT_ID, COURSE_ID)).thenReturn(Optional.of(outcome));

        listener.on(created());

        verify(publisher).publish(outcome);
    }

    @Test
    void nothingToPublishWhenReservationWasReleased() {
        when(seats.reserve(ENROLLMENT_ID, COURSE_ID)).thenReturn(Optional.empty());

        listener.on(created());

        verifyNoInteractions(publisher);
    }

    @Test
    void retriesOnVersionConflict() {
        SeatOutcome outcome = SeatOutcome.reserved(ENROLLMENT_ID, COURSE_ID);
        when(seats.reserve(ENROLLMENT_ID, COURSE_ID))
                .thenThrow(conflict())
                .thenReturn(Optional.of(outcome));

        listener.on(created());

        verify(seats, times(2)).reserve(ENROLLMENT_ID, COURSE_ID);
        verify(publisher).publish(outcome);
    }

    @Test
    void givesUpAfterMaxAttempts() {
        when(seats.reserve(ENROLLMENT_ID, COURSE_ID)).thenThrow(conflict());

        assertThatThrownBy(() -> listener.on(created()))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);
        verify(seats, times(EnrollmentEventsListener.MAX_ATTEMPTS)).reserve(ENROLLMENT_ID, COURSE_ID);
        verify(publisher, never()).publish(any());
    }

    @Test
    void enrollmentCancelledReleasesSeat() {
        when(seats.release(ENROLLMENT_ID)).thenReturn(true);

        listener.on(new EnrollmentCancelled(UUID.randomUUID(), Instant.now(), ENROLLMENT_ID, COURSE_ID, "Payment failed"));

        verify(seats).release(ENROLLMENT_ID);
        verifyNoInteractions(publisher);
    }

    @Test
    void enrollmentCancelledWithoutReservedSeatIsIgnored() {
        when(seats.release(ENROLLMENT_ID)).thenReturn(false);

        assertThatCode(() -> listener.on(
                new EnrollmentCancelled(UUID.randomUUID(), Instant.now(), ENROLLMENT_ID, COURSE_ID, "Seat rejected")))
                .doesNotThrowAnyException();
        verify(seats).release(ENROLLMENT_ID);
        verifyNoInteractions(publisher);
    }

    @Test
    void otherEventsAreIgnored() {
        listener.onOther(new EnrollmentCompleted(UUID.randomUUID(), Instant.now(), ENROLLMENT_ID, 1L, COURSE_ID));

        verifyNoInteractions(seats, publisher);
    }
}
