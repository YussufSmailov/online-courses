package kz.onlinecourses.enrollment.application;

import kz.onlinecourses.enrollment.domain.Enrollment;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = EnrollmentFlowProperties.PREFIX, name = EnrollmentFlowProperties.PAYMENT_STEP_ENABLED,
        havingValue = "true")
class PaymentStepHandler implements SeatReservedHandler {

    private final ApplicationEventPublisher events;

    PaymentStepHandler(ApplicationEventPublisher events) {
        this.events = events;
    }

    @Override
    public void onSeatReserved(Enrollment enrollment) {
        enrollment.awaitPayment();
        events.publishEvent(EnrollmentEvents.paymentRequested(enrollment));
    }
}
