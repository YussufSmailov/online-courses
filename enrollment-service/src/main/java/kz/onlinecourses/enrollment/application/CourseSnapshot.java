package kz.onlinecourses.enrollment.application;

import kz.onlinecourses.enrollment.domain.Money;

/**
 * A course as course-service saw it at the moment of the call.
 *
 * <p>status is a String, not course-service's enum: we must not depend on another service's
 * classes, and an unknown new status must not break JSON reading here.
 */
public record CourseSnapshot(Long id, String title, String status, Money price) {

    static final String PUBLISHED = "PUBLISHED";

    /** Only a published course accepts enrollments. */
    public boolean isPublished() {
        return PUBLISHED.equals(status);
    }
}
