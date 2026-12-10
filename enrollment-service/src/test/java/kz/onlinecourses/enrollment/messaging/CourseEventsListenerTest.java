package kz.onlinecourses.enrollment.messaging;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Instant;
import java.util.UUID;
import kz.onlinecourses.common.events.SeatRejected;
import kz.onlinecourses.common.events.SeatReserved;
import kz.onlinecourses.enrollment.application.EnrollmentSagaService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CourseEventsListenerTest {

    @Mock
    private EnrollmentSagaService saga;

    @InjectMocks
    private CourseEventsListener listener;

    @Test
    void seatReservedGoesToSaga() {
        listener.on(new SeatReserved(UUID.randomUUID(), Instant.now(), 100L, 10L));

        verify(saga).onSeatReserved(100L);
    }

    @Test
    void seatRejectedGoesToSagaWithReason() {
        listener.on(new SeatRejected(UUID.randomUUID(), Instant.now(), 100L, 10L, "No seats left"));

        verify(saga).onSeatRejected(100L, "No seats left");
    }

    @Test
    void otherEventTypesAreIgnored() {
        listener.onOther("something else");

        verifyNoInteractions(saga);
    }
}
