package kz.onlinecourses.enrollment.application;

import static kz.onlinecourses.enrollment.persistence.EnrollmentSpecifications.hasCourseId;
import static kz.onlinecourses.enrollment.persistence.EnrollmentSpecifications.hasStatus;

import java.util.List;
import kz.onlinecourses.common.error.BusinessRuleException;
import kz.onlinecourses.common.error.ConflictException;
import kz.onlinecourses.common.error.ForbiddenOperationException;
import kz.onlinecourses.common.error.NotFoundException;
import kz.onlinecourses.enrollment.domain.Enrollment;
import kz.onlinecourses.enrollment.domain.EnrollmentStatus;
import kz.onlinecourses.enrollment.domain.EnrollmentStatusHistory;
import kz.onlinecourses.enrollment.persistence.EnrollmentRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Use cases of enrollments. Each public method is one transaction.
 *
 * <p>The service loads, checks rules that need other data (duplicates, the course, who is
 * calling) and saves. Status rules themselves are inside {@link Enrollment}.
 *
 * <p>{@code userId} / {@code studentId} is the caller: for now from the X-User-Id header,
 * in task #9 from the JWT.
 */
@Service
public class EnrollmentService {

    private final EnrollmentRepository enrollments;
    private final CourseCatalog courseCatalog;

    public EnrollmentService(EnrollmentRepository enrollments, CourseCatalog courseCatalog) {
        this.enrollments = enrollments;
        this.courseCatalog = courseCatalog;
    }

    /**
     * Creates a PENDING enrollment with the current course price.
     *
     * <p>Order of checks: the duplicate first (local and cheap), then the course (an HTTP call).
     * The duplicate check here gives a clear 409 message; the partial unique index in V1__init.sql
     * catches the rare case of two requests at the same moment (also 409).
     *
     * <p>Trade-off: the HTTP call runs inside the transaction, so a DB connection is held for up
     * to the read timeout (3 s). Acceptable for this project; task #9 adds the circuit breaker.
     */
    @Transactional
    public Enrollment enroll(Long studentId, Long courseId) {
        if (enrollments.existsByStudentIdAndCourseIdAndStatusIn(studentId, courseId, EnrollmentStatus.OPEN)) {
            throw new ConflictException("You already have an open enrollment in course " + courseId);
        }
        CourseSnapshot course = courseCatalog.getCourse(courseId);
        if (!course.isPublished()) {
            throw new BusinessRuleException("Course " + courseId + " is not open for enrollment");
        }
        return enrollments.save(Enrollment.create(studentId, courseId, course.price()));
    }

    @Transactional(readOnly = true)
    public Enrollment get(Long enrollmentId) {
        return load(enrollmentId);
    }

    @Transactional(readOnly = true)
    public Page<Enrollment> findMy(Long studentId, Pageable pageable) {
        return enrollments.findByStudentId(studentId, pageable);
    }

    /** One SELECT for the page and one COUNT, whatever the page size. */
    @Transactional(readOnly = true)
    public Page<Enrollment> search(EnrollmentSearchCriteria criteria, Pageable pageable) {
        Specification<Enrollment> filter = Specification.allOf(
                hasStatus(criteria.status()),
                hasCourseId(criteria.courseId()));
        return enrollments.findAll(filter, pageable);
    }

    @Transactional
    public void cancel(Long enrollmentId, String reason, Long userId) {
        Enrollment enrollment = load(enrollmentId);
        requireOwner(enrollment, userId, "Only the student of the enrollment can cancel it");
        enrollment.cancel(reason); // managed entity: Hibernate writes the change at commit
    }

    @Transactional
    public Enrollment complete(Long enrollmentId, Long userId) {
        Enrollment enrollment = load(enrollmentId);
        requireOwner(enrollment, userId, "Only the student of the enrollment can complete it");
        enrollment.complete();
        return enrollment;
    }

    /** Oldest entry first. Loaded together with the enrollment in one query. */
    @Transactional(readOnly = true)
    public List<EnrollmentStatusHistory> history(Long enrollmentId) {
        return enrollments.findWithHistoryById(enrollmentId)
                .orElseThrow(() -> NotFoundException.of("Enrollment", enrollmentId))
                .getHistory();
    }

    // ---- helpers --------------------------------------------------------------------

    private Enrollment load(Long enrollmentId) {
        return enrollments.findById(enrollmentId)
                .orElseThrow(() -> NotFoundException.of("Enrollment", enrollmentId));
    }

    /** Temporary rule until roles come with the JWT (task #9): teachers/admins will be allowed too. */
    private static void requireOwner(Enrollment enrollment, Long userId, String message) {
        if (!enrollment.isOwnedBy(userId)) {
            throw new ForbiddenOperationException(message);
        }
    }
}
