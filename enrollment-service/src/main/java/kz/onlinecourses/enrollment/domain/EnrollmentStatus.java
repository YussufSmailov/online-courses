package kz.onlinecourses.enrollment.domain;

import java.util.EnumSet;
import java.util.Set;

/**
 * Life cycle of an enrollment (see docs/architecture.md):
 *
 * <pre>
 * PENDING --awaitPayment()--> AWAITING_PAYMENT --confirm()--> ACTIVE --complete()--> COMPLETED
 * PENDING --confirm()--> ACTIVE                          (flow without the payment step)
 * PENDING / AWAITING_PAYMENT / ACTIVE --cancel(reason)--> CANCELLED
 * </pre>
 *
 * CANCELLED and COMPLETED are final ("closed"): nothing can change them any more.
 */
public enum EnrollmentStatus {
    PENDING,
    AWAITING_PAYMENT,
    ACTIVE,
    CANCELLED,
    COMPLETED;

    /** Statuses of an enrollment that is still open: a student may have only one per course. */
    public static final Set<EnrollmentStatus> OPEN = Set.copyOf(EnumSet.of(PENDING, AWAITING_PAYMENT, ACTIVE));

    public boolean isClosed() {
        return !OPEN.contains(this);
    }
}
