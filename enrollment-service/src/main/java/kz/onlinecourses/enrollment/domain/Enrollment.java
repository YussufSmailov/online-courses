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

@Entity
@Table(name = "enrollments")
public class Enrollment {

    public static final int MAX_REASON_LENGTH = 500;
    public static final int MAX_PAYMENT_METHOD_LENGTH = 30;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "student_id", nullable = false, updatable = false)
    private Long studentId;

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

    @OneToMany(mappedBy = "enrollment", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("changedAt ASC, id ASC")
    private List<EnrollmentStatusHistory> history = new ArrayList<>();

    protected Enrollment() {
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

    public void awaitPayment() {
        moveTo(AWAITING_PAYMENT, null, EnumSet.of(PENDING));
    }

    public void confirm() {
        moveTo(ACTIVE, null, EnumSet.of(PENDING, AWAITING_PAYMENT));
    }

    public void cancel(String reason) {
        moveTo(CANCELLED, normalizeReason(reason), EnumSet.of(PENDING, AWAITING_PAYMENT, ACTIVE));
    }

    public void complete() {
        moveTo(COMPLETED, null, EnumSet.of(ACTIVE));
    }

    public boolean isOpen() {
        return !status.isClosed();
    }

    public boolean isOwnedBy(Long userId) {
        return studentId.equals(userId);
    }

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

    public List<EnrollmentStatusHistory> getHistory() {
        return Collections.unmodifiableList(history);
    }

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
