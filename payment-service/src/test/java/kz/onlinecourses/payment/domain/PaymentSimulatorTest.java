package kz.onlinecourses.payment.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class PaymentSimulatorTest {

    private final PaymentSimulator simulator = new PaymentSimulator(new BigDecimal("500000"), List.of("declined_card"));

    @Test
    void ordinaryPaymentIsApproved() {
        PaymentDecision decision = simulator.decide(new BigDecimal("25000"), "CARD");

        assertThat(decision.approved()).isTrue();
        assertThat(decision.reason()).isNull();
    }

    @Test
    void freeCourseIsApproved() {
        assertThat(simulator.decide(BigDecimal.ZERO, null).approved()).isTrue();
    }

    @Test
    void declinedMethodIsDeclinedWhateverTheCase() {
        PaymentDecision decision = simulator.decide(new BigDecimal("100"), "Declined_Card");

        assertThat(decision.approved()).isFalse();
        assertThat(decision.reason()).isEqualTo("Card declined");
    }

    @Test
    void amountAtTheLimitIsApprovedAboveIsDeclined() {
        assertThat(simulator.decide(new BigDecimal("500000"), "CARD").approved()).isTrue();

        PaymentDecision decision = simulator.decide(new BigDecimal("500000.01"), "CARD");

        assertThat(decision.approved()).isFalse();
        assertThat(decision.reason()).contains("exceeds the limit of 500000");
    }
}
