package kz.onlinecourses.payment.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import kz.onlinecourses.common.error.ForbiddenOperationException;
import kz.onlinecourses.common.error.NotFoundException;
import kz.onlinecourses.common.events.PaymentFailed;
import kz.onlinecourses.common.events.PaymentRequested;
import kz.onlinecourses.common.events.PaymentSucceeded;
import kz.onlinecourses.common.security.CurrentUser;
import kz.onlinecourses.payment.domain.Payment;
import kz.onlinecourses.payment.domain.PaymentSimulator;
import kz.onlinecourses.payment.domain.PaymentStatus;
import kz.onlinecourses.payment.domain.PaymentStatusHistory;
import kz.onlinecourses.payment.persistence.PaymentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    private static final Long ENROLLMENT_ID = 100L;
    private static final Long STUDENT_ID = 1L;

    @Mock
    private PaymentRepository payments;

    @Mock
    private CurrentUser currentUser;

    @Mock
    private ApplicationEventPublisher events;

    private SimpleMeterRegistry registry;
    private PaymentService service;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        PaymentSimulator simulator = new PaymentSimulator(new BigDecimal("500000"), List.of("DECLINED_CARD"));
        service = new PaymentService(payments, simulator, currentUser, events, new PaymentMetrics(registry));
    }

    private static PaymentRequested request(String amount, String method) {
        return new PaymentRequested(UUID.randomUUID(), Instant.now(), ENROLLMENT_ID, STUDENT_ID,
                new BigDecimal(amount), method);
    }

    private void saveAssignsId(long id) {
        when(payments.save(any(Payment.class))).thenAnswer(invocation -> {
            Payment payment = invocation.getArgument(0);
            ReflectionTestUtils.setField(payment, "id", id);
            return payment;
        });
    }

    private Object publishedPayload() {
        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(events).publishEvent(captor.capture());
        assertThat(captor.getValue()).isInstanceOf(IntegrationEvent.class);
        IntegrationEvent event = (IntegrationEvent) captor.getValue();
        assertThat(event.enrollmentId()).isEqualTo(ENROLLMENT_ID);
        return event.payload();
    }

    private double counter(String name) {
        return registry.get(name).counter().count();
    }

    @Test
    void approvedPaymentIsStoredAndAnnouncedAsSucceeded() {
        when(payments.findByEnrollmentId(ENROLLMENT_ID)).thenReturn(Optional.empty());
        saveAssignsId(7L);

        Payment payment = service.process(request("25000", "CARD"));

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.SUCCEEDED);
        assertThat(publishedPayload()).isInstanceOfSatisfying(PaymentSucceeded.class, event -> {
            assertThat(event.enrollmentId()).isEqualTo(ENROLLMENT_ID);
            assertThat(event.paymentId()).isEqualTo(7L);
        });
        assertThat(counter("payments.succeeded")).isEqualTo(1.0);
        assertThat(registry.get("payments.amount").summary().totalAmount()).isEqualTo(25000.0);
    }

    @Test
    void declinedPaymentIsStoredAndAnnouncedAsFailedWithReason() {
        when(payments.findByEnrollmentId(ENROLLMENT_ID)).thenReturn(Optional.empty());
        saveAssignsId(8L);

        Payment payment = service.process(request("25000", "DECLINED_CARD"));

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.FAILED);
        assertThat(publishedPayload()).isInstanceOfSatisfying(PaymentFailed.class,
                event -> assertThat(event.reason()).isEqualTo("Card declined"));
        assertThat(counter("payments.failed")).isEqualTo(1.0);
        assertThat(registry.get("payments.amount").summary().count()).isZero();
    }

    @Test
    void repeatedRequestDoesNotChargeAgainButResendsTheStoredResult() {
        Payment stored = Payment.failed(ENROLLMENT_ID, STUDENT_ID, new BigDecimal("25000"), "CARD", "Card declined");
        ReflectionTestUtils.setField(stored, "id", 9L);
        when(payments.findByEnrollmentId(ENROLLMENT_ID)).thenReturn(Optional.of(stored));

        Payment payment = service.process(request("25000", "CARD"));

        assertThat(payment).isSameAs(stored);
        verify(payments, never()).save(any());
        assertThat(publishedPayload()).isInstanceOf(PaymentFailed.class);
        assertThat(counter("payments.failed")).isZero();
    }

    @Test
    void requestWithoutAmountIsABrokenContract() {
        PaymentRequested broken = new PaymentRequested(UUID.randomUUID(), Instant.now(), ENROLLMENT_ID, STUDENT_ID,
                null, "CARD");

        assertThatThrownBy(() -> service.process(broken)).isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(payments, events);
    }

    @Test
    void ownerSeesThePayment() {
        Payment stored = Payment.succeeded(ENROLLMENT_ID, STUDENT_ID, BigDecimal.TEN, "CARD");
        when(payments.findById(7L)).thenReturn(Optional.of(stored));
        when(currentUser.isOwnerOrAdmin(STUDENT_ID)).thenReturn(true);

        assertThat(service.get(7L)).isSameAs(stored);
    }

    @Test
    void otherStudentGets403() {
        when(payments.findById(7L)).thenReturn(Optional.of(
                Payment.succeeded(ENROLLMENT_ID, STUDENT_ID, BigDecimal.TEN, "CARD")));
        when(currentUser.isOwnerOrAdmin(STUDENT_ID)).thenReturn(false);

        assertThatThrownBy(() -> service.get(7L)).isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void unknownPaymentIs404BeforeAnyOwnershipCheck() {
        when(payments.findById(7L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(7L)).isInstanceOf(NotFoundException.class);
        verifyNoInteractions(currentUser);
    }

    @Test
    void enrollmentWithoutPaymentIs404() {
        when(payments.findByEnrollmentId(ENROLLMENT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getByEnrollment(ENROLLMENT_ID))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("enrollment " + ENROLLMENT_ID);
    }

    @Test
    void ownerSeesTheHistory() {
        Payment stored = Payment.failed(ENROLLMENT_ID, STUDENT_ID, BigDecimal.TEN, "CARD", "Card declined");
        when(payments.findWithHistoryById(7L)).thenReturn(Optional.of(stored));
        when(currentUser.isOwnerOrAdmin(STUDENT_ID)).thenReturn(true);

        assertThat(service.history(7L)).extracting(PaymentStatusHistory::getStatus)
                .containsExactly(PaymentStatus.PENDING, PaymentStatus.FAILED);
    }

    @Test
    void otherStudentCannotSeeTheHistory() {
        when(payments.findWithHistoryById(7L)).thenReturn(Optional.of(
                Payment.succeeded(ENROLLMENT_ID, STUDENT_ID, BigDecimal.TEN, "CARD")));
        when(currentUser.isOwnerOrAdmin(STUDENT_ID)).thenReturn(false);

        assertThatThrownBy(() -> service.history(7L)).isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void historyOfUnknownPaymentIs404() {
        when(payments.findWithHistoryById(7L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.history(7L)).isInstanceOf(NotFoundException.class);
        verifyNoInteractions(currentUser);
    }
}
