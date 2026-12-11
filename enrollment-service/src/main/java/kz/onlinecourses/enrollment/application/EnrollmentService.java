package kz.onlinecourses.enrollment.application;

import static kz.onlinecourses.enrollment.persistence.EnrollmentSpecifications.hasCourseId;
import static kz.onlinecourses.enrollment.persistence.EnrollmentSpecifications.hasStatus;

import java.util.List;
import kz.onlinecourses.common.error.BusinessRuleException;
import kz.onlinecourses.common.error.ConflictException;
import kz.onlinecourses.common.error.ForbiddenOperationException;
import kz.onlinecourses.common.error.NotFoundException;
import kz.onlinecourses.common.security.CurrentUser;
import kz.onlinecourses.enrollment.domain.Enrollment;
import kz.onlinecourses.enrollment.domain.EnrollmentStatus;
import kz.onlinecourses.enrollment.domain.EnrollmentStatusHistory;
import kz.onlinecourses.enrollment.persistence.EnrollmentRepository;
import org.springframework.context.ApplicationEventPublisher;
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
 */
@Service
public class EnrollmentService {

    static final String CANCELLED_BY_USER = "Cancelled by user";

    private final EnrollmentRepository enrollments;
    private final CourseCatalog courseCatalog;
    private final CurrentUser currentUser;
    private final ApplicationEventPublisher events;
    private final EnrollmentMetrics metrics;

    public EnrollmentService(EnrollmentRepository enrollments, CourseCatalog courseCatalog,
                             CurrentUser currentUser, ApplicationEventPublisher events, EnrollmentMetrics metrics) {
        this.enrollments = enrollments;
        this.courseCatalog = courseCatalog;
        this.currentUser = currentUser;
        this.events = events;
        this.metrics = metrics;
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
    public Enrollment enroll(Long studentId, Long courseId, String paymentMethod) {
        if (enrollments.existsByStudentIdAndCourseIdAndStatusIn(studentId, courseId, EnrollmentStatus.OPEN)) {
            throw new ConflictException("You already have an open enrollment in course " + courseId);
        }
        CourseSnapshot course = courseCatalog.getCourse(courseId);
        if (!course.isPublished()) {
            throw new BusinessRuleException("Course " + courseId + " is not open for enrollment");
        }
        Enrollment enrollment = enrollments.save(Enrollment.create(studentId, courseId, course.price(), paymentMethod));
        events.publishEvent(EnrollmentEvents.created(enrollment));
        metrics.enrollmentCreated();
        return enrollment;
    }

    @Transactional(readOnly = true)
    public Enrollment get(Long enrollmentId) {
        Enrollment enrollment = load(enrollmentId);
        requireOwnerOrAdmin(enrollment, "Only the student of the enrollment or an admin can see it");
        return enrollment;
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
    public void cancel(Long enrollmentId, String reason) {
        Enrollment enrollment = load(enrollmentId);
        requireOwnerOrAdmin(enrollment, "Only the student of the enrollment or an admin can cancel it");
        enrollment.cancel(reason); // managed entity: Hibernate writes the change at commit
        events.publishEvent(EnrollmentEvents.cancelled(enrollment, CANCELLED_BY_USER));
        metrics.enrollmentCancelled(EnrollmentMetrics.CancelReason.USER);
    }

    @Transactional
    public Enrollment complete(Long enrollmentId) {
        Enrollment enrollment = load(enrollmentId);
        requireOwnerOrAdmin(enrollment, "Only the student of the enrollment or an admin can complete it");
        enrollment.complete();
        events.publishEvent(EnrollmentEvents.completed(enrollment));
        return enrollment;
    }

    /** Oldest entry first. Loaded together with the enrollment in one query. */
    @Transactional(readOnly = true)
    public List<EnrollmentStatusHistory> history(Long enrollmentId) {
        Enrollment enrollment = enrollments.findWithHistoryById(enrollmentId)
                .orElseThrow(() -> NotFoundException.of("Enrollment", enrollmentId));
        requireOwnerOrAdmin(enrollment, "Only the student of the enrollment or an admin can see its history");
        return enrollment.getHistory();
    }

    // ---- helpers --------------------------------------------------------------------

    private Enrollment load(Long enrollmentId) {
        return enrollments.findById(enrollmentId)
                .orElseThrow(() -> NotFoundException.of("Enrollment", enrollmentId));
    }

    private void requireOwnerOrAdmin(Enrollment enrollment, String message) {
        if (!currentUser.isOwnerOrAdmin(enrollment.getStudentId())) {
            throw new ForbiddenOperationException(message);
        }
    }
}
