package kz.onlinecourses.enrollment.application;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("enrollment.flow")
public record EnrollmentFlowProperties(boolean paymentStepEnabled) {

    static final String PREFIX = "enrollment.flow";
    static final String PAYMENT_STEP_ENABLED = "payment-step-enabled";
}
