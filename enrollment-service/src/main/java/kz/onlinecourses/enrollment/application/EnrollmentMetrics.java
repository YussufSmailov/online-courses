package kz.onlinecourses.enrollment.application;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.EnumMap;
import java.util.Map;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Component
public class EnrollmentMetrics {

    public enum CancelReason {
        USER("user"),
        SEAT_REJECTED("seat_rejected"),
        PAYMENT_FAILED("payment_failed");

        private final String tag;

        CancelReason(String tag) {
            this.tag = tag;
        }

        public String tag() {
            return tag;
        }
    }

    private final Counter created;
    private final Map<CancelReason, Counter> cancelled = new EnumMap<>(CancelReason.class);

    public EnrollmentMetrics(MeterRegistry registry) {
        created = Counter.builder("enrollments.requested")
                .description("Enrollments created")
                .register(registry);
        for (CancelReason reason : CancelReason.values()) {
            cancelled.put(reason, Counter.builder("enrollments.cancelled")
                    .description("Enrollments cancelled, by reason")
                    .tag("reason", reason.tag())
                    .register(registry));
        }
    }

    public void enrollmentCreated() {
        afterCommit(created::increment);
    }

    public void enrollmentCancelled(CancelReason reason) {
        afterCommit(cancelled.get(reason)::increment);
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
