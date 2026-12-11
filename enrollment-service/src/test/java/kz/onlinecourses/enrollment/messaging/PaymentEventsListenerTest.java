package kz.onlinecourses.enrollment.messaging;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Instant;
import java.util.UUID;
import kz.onlinecourses.common.events.PaymentFailed;
import kz.onlinecourses.common.events.PaymentSucceeded;
import kz.onlinecourses.enrollment.application.EnrollmentSagaService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PaymentEventsListenerTest {

    @Mock
    private EnrollmentSagaService saga;

    @InjectMocks
    private PaymentEventsListener listener;

    @Test
    void paymentSucceededGoesToSaga() {
        listener.on(new PaymentSucceeded(UUID.randomUUID(), Instant.now(), 100L, 7L));

        verify(saga).onPaymentSucceeded(100L);
    }

    @Test
    void paymentFailedGoesToSagaWithReason() {
        listener.on(new PaymentFailed(UUID.randomUUID(), Instant.now(), 100L, "Card declined"));

        verify(saga).onPaymentFailed(100L, "Card declined");
    }

    @Test
    void otherEventTypesAreIgnored() {
        listener.onOther("something else");

        verifyNoInteractions(saga);
    }
}
