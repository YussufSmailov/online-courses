package kz.onlinecourses.enrollment.application;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class SeatReservedHandlerSelectionTest {

    private final ApplicationContextRunner context = new ApplicationContextRunner()
            .withUserConfiguration(DirectActivationHandler.class, PaymentStepHandler.class);

    @Test
    void propertyMissing_directActivation() {
        context.run(ctx -> assertThat(ctx).getBean(SeatReservedHandler.class).isInstanceOf(DirectActivationHandler.class));
    }

    @Test
    void propertyFalse_directActivation() {
        context.withPropertyValues("enrollment.flow.payment-step-enabled=false")
                .run(ctx -> assertThat(ctx).getBean(SeatReservedHandler.class).isInstanceOf(DirectActivationHandler.class));
    }

    @Test
    void propertyTrue_paymentStep() {
        context.withPropertyValues("enrollment.flow.payment-step-enabled=true")
                .run(ctx -> assertThat(ctx).getBean(SeatReservedHandler.class).isInstanceOf(PaymentStepHandler.class));
    }
}
