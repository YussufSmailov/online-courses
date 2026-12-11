package kz.onlinecourses.enrollment.domain;

import java.util.EnumSet;
import java.util.Set;

public enum EnrollmentStatus {
    PENDING,
    AWAITING_PAYMENT,
    ACTIVE,
    CANCELLED,
    COMPLETED;

    public static final Set<EnrollmentStatus> OPEN = Set.copyOf(EnumSet.of(PENDING, AWAITING_PAYMENT, ACTIVE));

    public boolean isClosed() {
        return !OPEN.contains(this);
    }
}
