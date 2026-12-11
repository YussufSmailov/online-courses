package kz.onlinecourses.enrollment.application;

import kz.onlinecourses.enrollment.domain.EnrollmentStatus;

public record EnrollmentSearchCriteria(EnrollmentStatus status, Long courseId) {
}
