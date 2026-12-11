package kz.onlinecourses.payment.application;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.MeterRegistry;
import kz.onlinecourses.payment.domain.Payment;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Component
public class PaymentMetrics {

    private final Counter succeeded;
    private final Counter failed;
    private final DistributionSummary charged;
    private final Counter certificatesIssued;

    public PaymentMetrics(MeterRegistry registry) {
        succeeded = Counter.builder("payments.succeeded")
                .description("Payments that succeeded")
                .register(registry);
        failed = Counter.builder("payments.failed")
                .description("Payments that were declined")
                .register(registry);
        charged = DistributionSummary.builder("payments.amount")
                .description("Amount of succeeded payments")
                .baseUnit(Payment.CURRENCY)
                .register(registry);
        certificatesIssued = Counter.builder("certificates.issued")
                .description("Certificates issued for completed enrollments")
                .register(registry);
    }

    public void paymentProcessed(Payment payment) {
        afterCommit(() -> {
            if (payment.isSucceeded()) {
                succeeded.increment();
                charged.record(payment.getAmount().doubleValue());
            } else {
                failed.increment();
            }
        });
    }

    public void certificateIssued() {
        afterCommit(certificatesIssued::increment);
    }

    private static void afterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }
}
