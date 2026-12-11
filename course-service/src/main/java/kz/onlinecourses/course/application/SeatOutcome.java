package kz.onlinecourses.course.application;

import kz.onlinecourses.course.domain.SeatRejectionReason;

public record SeatOutcome(Long enrollmentId, Long courseId, boolean reserved, SeatRejectionReason rejectionReason) {

    public static SeatOutcome reserved(Long enrollmentId, Long courseId) {
        return new SeatOutcome(enrollmentId, courseId, true, null);
    }

    public static SeatOutcome rejected(Long enrollmentId, Long courseId, SeatRejectionReason reason) {
        return new SeatOutcome(enrollmentId, courseId, false, reason);
    }
}
