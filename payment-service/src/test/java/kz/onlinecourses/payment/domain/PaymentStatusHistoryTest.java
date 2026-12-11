package kz.onlinecourses.payment.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.math.BigDecimal;
import kz.onlinecourses.common.error.BusinessRuleException;
import org.junit.jupiter.api.Test;

class PaymentStatusHistoryTest {

    private static Payment pending() {
        return Payment.request(10L, 1L, new BigDecimal("25000"), "CARD");
    }

    @Test
    void newPaymentIsPendingWithOneHistoryEntry() {
        Payment payment = pending();

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(payment.getHistory()).extracting(PaymentStatusHistory::getStatus)
                .containsExactly(PaymentStatus.PENDING);
        assertThat(payment.getHistory().get(0).getChangedAt()).isNotNull();
        assertThat(payment.getHistory().get(0).getReason()).isNull();
    }

    @Test
    void succeedAddsSucceededEntry() {
        Payment payment = pending();

        payment.succeed();

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.SUCCEEDED);
        assertThat(payment.getHistory()).extracting(PaymentStatusHistory::getStatus)
                .containsExactly(PaymentStatus.PENDING, PaymentStatus.SUCCEEDED);
    }

    @Test
    void failAddsFailedEntryWithReason() {
        Payment payment = pending();

        payment.fail(" Card declined ");

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.FAILED);
        assertThat(payment.getFailureReason()).isEqualTo("Card declined");
        assertThat(payment.getHistory()).extracting(PaymentStatusHistory::getStatus, PaymentStatusHistory::getReason)
                .containsExactly(
                        tuple(PaymentStatus.PENDING, null),
                        tuple(PaymentStatus.FAILED, "Card declined"));
    }

    @Test
    void factoriesRecordTheWholePath() {
        assertThat(Payment.succeeded(10L, 1L, BigDecimal.TEN, "CARD").getHistory()).hasSize(2);
        assertThat(Payment.failed(10L, 1L, BigDecimal.TEN, "CARD", "Card declined").getHistory()).hasSize(2);
    }

    @Test
    void finishedPaymentCannotChangeAgain() {
        Payment payment = Payment.succeeded(10L, 1L, BigDecimal.TEN, "CARD");

        assertThatThrownBy(() -> payment.fail("late decline")).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(payment::succeed).isInstanceOf(BusinessRuleException.class);
        assertThat(payment.getHistory()).hasSize(2);
    }

    @Test
    void failWithoutReasonIsRefusedAndNothingIsRecorded() {
        Payment payment = pending();

        assertThatThrownBy(() -> payment.fail(" ")).isInstanceOf(IllegalArgumentException.class);
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(payment.getHistory()).hasSize(1);
    }

    @Test
    void historyCannotBeChangedFromOutside() {
        Payment payment = pending();

        assertThatThrownBy(() -> payment.getHistory().clear()).isInstanceOf(UnsupportedOperationException.class);
    }
}
