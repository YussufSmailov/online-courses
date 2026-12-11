package kz.onlinecourses.enrollment.persistence;

import kz.onlinecourses.enrollment.domain.Enrollment;
import kz.onlinecourses.enrollment.domain.EnrollmentStatus;
import org.springframework.data.jpa.domain.Specification;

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
