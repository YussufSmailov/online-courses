package kz.onlinecourses.enrollment.messaging;

import kz.onlinecourses.common.events.PaymentFailed;
import kz.onlinecourses.common.events.PaymentSucceeded;
import kz.onlinecourses.common.events.Topics;
import kz.onlinecourses.enrollment.application.EnrollmentSagaService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaHandler;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@KafkaListener(topics = Topics.PAYMENT_EVENTS)
class PaymentEventsListener {

    private static final Logger log = LoggerFactory.getLogger(PaymentEventsListener.class);

    private final EnrollmentSagaService saga;

    PaymentEventsListener(EnrollmentSagaService saga) {
        this.saga = saga;
    }

    @KafkaHandler
    void on(PaymentSucceeded event) {
        log.info("PaymentSucceeded for enrollment {} (payment {})", event.enrollmentId(), event.paymentId());
        saga.onPaymentSucceeded(event.enrollmentId());
    }

    @KafkaHandler
    void on(PaymentFailed event) {
        log.info("PaymentFailed for enrollment {}: {}", event.enrollmentId(), event.reason());
        saga.onPaymentFailed(event.enrollmentId(), event.reason());
    }

    @KafkaHandler(isDefault = true)
    void onOther(Object event) {
        log.debug("Ignoring {} on {}", event.getClass().getSimpleName(), Topics.PAYMENT_EVENTS);
    }
}
