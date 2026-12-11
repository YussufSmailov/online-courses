package kz.onlinecourses.enrollment.application;

import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import kz.onlinecourses.enrollment.application.EnrollmentMetrics.CancelReason;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class EnrollmentMetricsTest {

    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final EnrollmentMetrics metrics = new EnrollmentMetrics(registry);

    @AfterEach
    void endFakeTransaction() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    private double created() {
        return registry.get("enrollments.requested").counter().count();
    }

    private double cancelled(String reason) {
        return registry.get("enrollments.cancelled").tag("reason", reason).counter().count();
    }

    @Test
    void everyReasonExistsWithZeroFromTheStart() {
        assertThat(cancelled("user")).isZero();
        assertThat(cancelled("seat_rejected")).isZero();
        assertThat(cancelled("payment_failed")).isZero();
    }

    @Test
    void cancelIsCountedUnderItsReason() {
        metrics.enrollmentCancelled(CancelReason.PAYMENT_FAILED);

        assertThat(cancelled("payment_failed")).isEqualTo(1);
        assertThat(cancelled("user")).isZero();
    }

    @Test
    void insideTransactionCountedOnlyAfterCommit() {
        TransactionSynchronizationManager.initSynchronization();

        metrics.enrollmentCreated();
        assertThat(created()).isZero();

        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        assertThat(created()).isEqualTo(1);
    }
}
