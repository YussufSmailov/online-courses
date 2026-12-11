package kz.onlinecourses.enrollment.application;

import kz.onlinecourses.enrollment.domain.Enrollment;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = EnrollmentFlowProperties.PREFIX, name = EnrollmentFlowProperties.PAYMENT_STEP_ENABLED,
        havingValue = "false", matchIfMissing = true)
class DirectActivationHandler implements SeatReservedHandler {

    @Override
    public void onSeatReserved(Enrollment enrollment) {
        enrollment.confirm();
    }
}
