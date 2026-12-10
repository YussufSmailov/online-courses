package kz.onlinecourses.enrollment.application;

import kz.onlinecourses.enrollment.domain.EnrollmentStatus;

/** Filters of the enrollment search. Every field is optional: null = do not filter by it. */
public record EnrollmentSearchCriteria(EnrollmentStatus status, Long courseId) {
}
