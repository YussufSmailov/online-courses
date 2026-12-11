package kz.onlinecourses.payment.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class PaymentTest {

    @Test
    void succeededPaymentHasNoReasonAndTwoDecimals() {
        Payment payment = Payment.succeeded(10L, 1L, new BigDecimal("25000"), "card");

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.SUCCEEDED);
        assertThat(payment.isSucceeded()).isTrue();
        assertThat(payment.getFailureReason()).isNull();
        assertThat(payment.getAmount()).isEqualTo(new BigDecimal("25000.00"));
        assertThat(payment.getCurrency()).isEqualTo("KZT");
        assertThat(payment.getMethod()).isEqualTo("CARD");
        assertThat(payment.getCreatedAt()).isNotNull();
    }

    @Test
    void blankMethodBecomesTheDefault() {
        assertThat(Payment.succeeded(10L, 1L, BigDecimal.ONE, null).getMethod()).isEqualTo(Payment.DEFAULT_METHOD);
        assertThat(Payment.succeeded(10L, 1L, BigDecimal.ONE, "  ").getMethod()).isEqualTo(Payment.DEFAULT_METHOD);
    }

    @Test
    void failedPaymentKeepsTheReason() {
        Payment payment = Payment.failed(10L, 1L, BigDecimal.TEN, "KASPI", " Card declined ");

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.FAILED);
        assertThat(payment.getFailureReason()).isEqualTo("Card declined");
    }

    @Test
    void failedPaymentWithoutReasonIsRefused() {
        assertThatThrownBy(() -> Payment.failed(10L, 1L, BigDecimal.TEN, "CARD", " "))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void tooLongReasonIsCutToTheColumnSize() {
        Payment payment = Payment.failed(10L, 1L, BigDecimal.TEN, "CARD", "x".repeat(500));

        assertThat(payment.getFailureReason()).hasSize(Payment.MAX_REASON_LENGTH);
    }

    @Test
    void negativeAmountIsRefused() {
        assertThatThrownBy(() -> Payment.succeeded(10L, 1L, new BigDecimal("-1"), "CARD"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void tooLongMethodIsRefused() {
        assertThatThrownBy(() -> Payment.normalizeMethod("M".repeat(31)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void enrollmentAndStudentAreRequired() {
        assertThatThrownBy(() -> Payment.succeeded(null, 1L, BigDecimal.ONE, "CARD"))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> Payment.succeeded(10L, null, BigDecimal.ONE, "CARD"))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void ownership() {
        Payment payment = Payment.succeeded(10L, 1L, BigDecimal.ONE, "CARD");

        assertThat(payment.isOwnedBy(1L)).isTrue();
        assertThat(payment.isOwnedBy(2L)).isFalse();
    }
}
