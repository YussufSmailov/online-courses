package kz.onlinecourses.course.persistence;

import java.math.BigDecimal;
import java.util.Locale;
import kz.onlinecourses.course.domain.Course;
import kz.onlinecourses.course.domain.CourseStatus;
import org.springframework.data.jpa.domain.Specification;

public final class CourseSpecifications {

    private CourseSpecifications() {
    }

    public static Specification<Course> hasCategory(String category) {
        return (root, query, cb) -> category == null || category.isBlank()
                ? null
                : cb.equal(cb.lower(root.get("category")), category.trim().toLowerCase(Locale.ROOT));
    }

    public static Specification<Course> priceAtMost(BigDecimal maxPrice) {
        return (root, query, cb) -> maxPrice == null
                ? null
                : cb.lessThanOrEqualTo(root.get("price").get("amount"), maxPrice);
    }

    public static Specification<Course> hasStatus(CourseStatus status) {
        return (root, query, cb) -> status == null
                ? null
                : cb.equal(root.get("status"), status);
    }

    public static Specification<Course> anyCourse() {
        return (root, query, cb) -> null;
    }

    public static Specification<Course> publishedOrDraftOf(Long teacherId) {
        return (root, query, cb) -> cb.or(
                cb.equal(root.get("status"), CourseStatus.PUBLISHED),
                cb.and(
                        cb.equal(root.get("status"), CourseStatus.DRAFT),
                        cb.equal(root.get("teacherId"), teacherId)));
    }
}
