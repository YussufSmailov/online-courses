package kz.onlinecourses.enrollment.domain;

import static kz.onlinecourses.enrollment.domain.EnrollmentStatus.ACTIVE;
import static kz.onlinecourses.enrollment.domain.EnrollmentStatus.AWAITING_PAYMENT;
import static kz.onlinecourses.enrollment.domain.EnrollmentStatus.CANCELLED;
import static kz.onlinecourses.enrollment.domain.EnrollmentStatus.COMPLETED;
import static kz.onlinecourses.enrollment.domain.EnrollmentStatus.PENDING;

import jakarta.persistence.AttributeOverride;
import jakarta.persistence.AttributeOverrides;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import kz.onlinecourses.common.error.BusinessRuleException;

/**
 * Aggregate root: one student's enrollment in one course.
 *
 * <p>The status changes only through the methods below (no setters). Each method knows from
 * which statuses it is allowed (see {@link EnrollmentStatus}); any other transition is refused
 * with {@link BusinessRuleException} (409). Every successful transition, and the creation
 * itself, appends an entry to {@link #getHistory() the history}.
 *
 * <p>{@code @Version}: if two requests change the same enrollment at the same time (e.g. the
 * student cancels while the payment result arrives), the second commit fails with an
 * optimistic lock error (409) instead of silently overwriting the first.
 *
 * <p>The price is copied from the course when the enrollment is created, so a later change
 * of the course price does not change what this student pays.
 */
@Entity
@Table(name = "enrollments")
public class Enrollment {

    public static final int MAX_REASON_LENGTH = 500;
    public static final int MAX_PAYMENT_METHOD_LENGTH = 30;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** User id from identity-service. Only an id: no FK, it is another database. */
    @Column(name = "student_id", nullable = false, updatable = false)
    private Long studentId;

    /** Course id from course-service. Only an id, for the same reason. */
    @Column(name = "course_id", nullable = false, updatable = false)
    private Long courseId;

    @Embedded
    @AttributeOverrides({
            @AttributeOverride(name = "amount", column = @Column(name = "price_amount", nullable = false, precision = 12, scale = 2, updatable = false)),
            @AttributeOverride(name = "currency", column = @Column(name = "price_currency", nullable = false, length = 3, updatable = false))
    })
    private Money price;

    @Column(name = "payment_method", length = MAX_PAYMENT_METHOD_LENGTH, updatable = false)
    private String paymentMethod;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EnrollmentStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Version
    @Column(nullable = false)
    private long version;

    /** Oldest first. Saved through the enrollment (cascade), there is no repository for it. */
    @OneToMany(mappedBy = "enrollment", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("changedAt ASC, id ASC")
    private List<EnrollmentStatusHistory> history = new ArrayList<>();

    protected Enrollment() {
        // for JPA
    }

    public static Enrollment create(Long studentId, Long courseId, Money price) {
        return create(studentId, courseId, price, null);
    }

    public static Enrollment create(Long studentId, Long courseId, Money price, String paymentMethod) {
        Enrollment enrollment = new Enrollment();
        enrollment.paymentMethod = normalizePaymentMethod(paymentMethod);
        enrollment.studentId = Objects.requireNonNull(studentId, "studentId");
        enrollment.courseId = Objects.requireNonNull(courseId, "courseId");
        enrollment.price = Objects.requireNonNull(price, "price");
        enrollment.createdAt = Instant.now();
        enrollment.status = PENDING;
        enrollment.record(PENDING, enrollment.createdAt, null);
        return enrollment;
    }

    // ---- transitions ----------------------------------------------------------------

    /** Saga with the payment step: the seat is reserved, now we wait for the payment. */
    public void awaitPayment() {
        moveTo(AWAITING_PAYMENT, null, EnumSet.of(PENDING));
    }

    /** The enrollment is confirmed (seat reserved, and paid if payment is on): it becomes ACTIVE. */
    public void confirm() {
        moveTo(ACTIVE, null, EnumSet.of(PENDING, AWAITING_PAYMENT));
    }

    /** Any open enrollment can be cancelled; the reason goes into the history. */
    public void cancel(String reason) {
        moveTo(CANCELLED, normalizeReason(reason), EnumSet.of(PENDING, AWAITING_PAYMENT, ACTIVE));
    }

    /** The student finished the course. Only an ACTIVE enrollment can be completed. */
    public void complete() {
        moveTo(COMPLETED, null, EnumSet.of(ACTIVE));
    }

    public boolean isOpen() {
        return !status.isClosed();
    }

    public boolean isOwnedBy(Long userId) {
        return studentId.equals(userId);
    }

    // ---- getters --------------------------------------------------------------------

    public Long getId() {
        return id;
    }

    public Long getStudentId() {
        return studentId;
    }

    public Long getCourseId() {
        return courseId;
    }

    public Money getPrice() {
        return price;
    }

    public String getPaymentMethod() {
        return paymentMethod;
    }

    public EnrollmentStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public long getVersion() {
        return version;
    }

    /** Read-only view: entries are added only by the transitions above. */
    public List<EnrollmentStatusHistory> getHistory() {
        return Collections.unmodifiableList(history);
    }

    // ---- helpers --------------------------------------------------------------------

    private void moveTo(EnrollmentStatus target, String reason, Set<EnrollmentStatus> allowedFrom) {
        if (!allowedFrom.contains(status)) {
            throw new BusinessRuleException("Enrollment " + (id != null ? id + " " : "")
                    + "cannot change status from " + status + " to " + target);
        }
        status = target;
        record(target, Instant.now(), reason);
    }

    private void record(EnrollmentStatus newStatus, Instant at, String reason) {
        history.add(new EnrollmentStatusHistory(this, newStatus, at, reason));
    }

    private static String normalizePaymentMethod(String paymentMethod) {
        if (paymentMethod == null || paymentMethod.isBlank()) {
            return null;
        }
        String trimmed = paymentMethod.trim();
        if (trimmed.length() > MAX_PAYMENT_METHOD_LENGTH) {
            throw new IllegalArgumentException("paymentMethod must be at most " + MAX_PAYMENT_METHOD_LENGTH + " characters");
        }
        return trimmed;
    }

    /** Blank reason = no reason. Longer than the column: refused, never cut silently. */
    private static String normalizeReason(String reason) {
        if (reason == null || reason.isBlank()) {
            return null;
        }
        String trimmed = reason.trim();
        if (trimmed.length() > MAX_REASON_LENGTH) {
            throw new IllegalArgumentException("reason must be at most " + MAX_REASON_LENGTH + " characters");
        }
        return trimmed;
    }
}
