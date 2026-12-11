package kz.onlinecourses.payment.messaging;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import kz.onlinecourses.common.events.EnrollmentCompleted;
import kz.onlinecourses.common.events.EnrollmentCreated;
import kz.onlinecourses.common.events.PaymentRequested;
import kz.onlinecourses.payment.application.CertificateService;
import kz.onlinecourses.payment.application.PaymentService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class EnrollmentEventsListenerTest {

    @Mock
    private PaymentService paymentService;

    @Mock
    private CertificateService certificateService;

    @InjectMocks
    private EnrollmentEventsListener listener;

    @Test
    void paymentRequestedGoesToPaymentService() {
        PaymentRequested event = new PaymentRequested(UUID.randomUUID(), Instant.now(), 5L, 1L,
                new BigDecimal("25000"), "CARD");

        listener.on(event);

        verify(paymentService).process(event);
        verifyNoInteractions(certificateService);
    }

    @Test
    void enrollmentCompletedGoesToCertificateService() {
        EnrollmentCompleted event = new EnrollmentCompleted(UUID.randomUUID(), Instant.now(), 5L, 1L, 3L);

        listener.on(event);

        verify(certificateService).issue(event);
        verifyNoInteractions(paymentService);
    }

    @Test
    void eventsForCourseServiceAreIgnored() {
        listener.onOther(new EnrollmentCreated(UUID.randomUUID(), Instant.now(), 5L, 1L, 3L, BigDecimal.TEN));

        verifyNoInteractions(paymentService, certificateService);
    }
}
