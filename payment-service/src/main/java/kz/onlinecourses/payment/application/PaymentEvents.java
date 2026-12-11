package kz.onlinecourses.payment.application;

import java.time.Instant;
import java.util.UUID;
import kz.onlinecourses.common.events.PaymentFailed;
import kz.onlinecourses.common.events.PaymentSucceeded;
import kz.onlinecourses.payment.domain.Payment;

final class PaymentEvents {

    private PaymentEvents() {
    }

    static IntegrationEvent result(Payment payment) {
        Object payload = payment.isSucceeded()
                ? new PaymentSucceeded(UUID.randomUUID(), Instant.now(), payment.getEnrollmentId(), payment.getId())
                : new PaymentFailed(UUID.randomUUID(), Instant.now(), payment.getEnrollmentId(), payment.getFailureReason());
        return new IntegrationEvent(payment.getEnrollmentId(), payload);
    }
}
