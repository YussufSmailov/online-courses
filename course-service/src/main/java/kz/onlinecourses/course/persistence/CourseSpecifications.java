package kz.onlinecourses.course.persistence;

import java.math.BigDecimal;
import java.util.Locale;
import kz.onlinecourses.course.domain.Course;
import kz.onlinecourses.course.domain.CourseStatus;
import org.springframework.data.jpa.domain.Specification;

/**
 * Filters of the catalog search. Each filter is optional: when its value is null the
 * Specification returns a null predicate, which Spring Data simply leaves out of WHERE.
 * So one query handles any combination of category / maxPrice / status.
 */
public final class CourseSpecifications {

    private CourseSpecifications() {
    }

    /** Case-insensitive: "Programming" finds "programming". */
    public static Specification<Course> hasCategory(String category) {
        return (root, query, cb) -> category == null || category.isBlank()
                ? null
                : cb.equal(cb.lower(root.get("category")), category.trim().toLowerCase(Locale.ROOT));
    }

    /** Compares the amount only: all prices in this project are in one currency (KZT). */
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
}
