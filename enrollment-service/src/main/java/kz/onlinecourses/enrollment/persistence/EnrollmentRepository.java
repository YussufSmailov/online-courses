package kz.onlinecourses.enrollment.persistence;

import java.util.Collection;
import java.util.Optional;
import kz.onlinecourses.enrollment.domain.Enrollment;
import kz.onlinecourses.enrollment.domain.EnrollmentStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/**
 * Enrollments with their status history (one aggregate, one repository: the history is saved
 * through the enrollment by cascade).
 *
 * <p>No N+1 on lists: list methods return enrollments only. Price is an embedded value in the
 * same row and history is never touched by the list mapping, so a page is one SELECT + one COUNT.
 */
public interface EnrollmentRepository extends JpaRepository<Enrollment, Long>, JpaSpecificationExecutor<Enrollment> {

    /** The "one open enrollment per course" check: {@code SELECT ... LIMIT 1}, no rows loaded. */
    boolean existsByStudentIdAndCourseIdAndStatusIn(Long studentId, Long courseId,
                                                    Collection<EnrollmentStatus> statuses);

    /** GET /my. */
    Page<Enrollment> findByStudentId(Long studentId, Pageable pageable);

    /** The enrollment and its history in one SELECT (LEFT JOIN), for GET /{id}/history. */
    @EntityGraph(attributePaths = "history")
    Optional<Enrollment> findWithHistoryById(Long id);
}
