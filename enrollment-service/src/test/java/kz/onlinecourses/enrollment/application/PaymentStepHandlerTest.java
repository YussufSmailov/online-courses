package kz.onlinecourses.enrollment.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

import kz.onlinecourses.common.events.PaymentRequested;
import kz.onlinecourses.enrollment.domain.Enrollment;
import kz.onlinecourses.enrollment.domain.EnrollmentStatus;
import kz.onlinecourses.enrollment.domain.Money;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
class PaymentStepHandlerTest {

    @Mock
    private ApplicationEventPublisher events;

    @InjectMocks
    private PaymentStepHandler handler;

    @Test
    void reservedSeatStartsPaymentForThePriceAndMethod() {
        Enrollment enrollment = Enrollment.create(1L, 10L, Money.of("25000", "KZT"), "CARD");

        handler.onSeatReserved(enrollment);

        assertThat(enrollment.getStatus()).isEqualTo(EnrollmentStatus.AWAITING_PAYMENT);
        ArgumentCaptor<IntegrationEvent> sent = ArgumentCaptor.forClass(IntegrationEvent.class);
        verify(events).publishEvent(sent.capture());
        assertThat(sent.getValue().payload()).isInstanceOfSatisfying(PaymentRequested.class, request -> {
            assertThat(request.studentId()).isEqualTo(1L);
            assertThat(request.amount()).isEqualByComparingTo("25000");
            assertThat(request.paymentMethod()).isEqualTo("CARD");
        });
    }
}
