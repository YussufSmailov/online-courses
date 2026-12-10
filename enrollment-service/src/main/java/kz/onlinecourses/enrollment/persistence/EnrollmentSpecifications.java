package kz.onlinecourses.enrollment.persistence;

import kz.onlinecourses.enrollment.domain.Enrollment;
import kz.onlinecourses.enrollment.domain.EnrollmentStatus;
import org.springframework.data.jpa.domain.Specification;

/**
 * Filters of the enrollment search. A null value gives a null predicate, which Spring Data
 * leaves out of WHERE, so one query handles any combination of status / courseId.
 */
public final class EnrollmentSpecifications {

    private EnrollmentSpecifications() {
    }

    public static Specification<Enrollment> hasStatus(EnrollmentStatus status) {
        return (root, query, cb) -> status == null ? null : cb.equal(root.get("status"), status);
    }

    public static Specification<Enrollment> hasCourseId(Long courseId) {
        return (root, query, cb) -> courseId == null ? null : cb.equal(root.get("courseId"), courseId);
    }
}
