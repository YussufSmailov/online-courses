package kz.onlinecourses.payment.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import kz.onlinecourses.common.error.BusinessRuleException;

@Entity
@Table(name = "payments")
public class Payment {

    public static final String CURRENCY = "KZT";
    public static final String DEFAULT_METHOD = "CARD";
    public static final int MAX_METHOD_LENGTH = 30;
    public static final int MAX_REASON_LENGTH = 200;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "enrollment_id", nullable = false, updatable = false)
    private Long enrollmentId;

    @Column(name = "student_id", nullable = false, updatable = false)
    private Long studentId;

    @Column(nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal amount;

    @Column(nullable = false, length = 3, updatable = false)
    private String currency;

    @Column(nullable = false, length = MAX_METHOD_LENGTH, updatable = false)
    private String method;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentStatus status;

    @Column(name = "failure_reason", length = MAX_REASON_LENGTH)
    private String failureReason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @OneToMany(mappedBy = "payment", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("changedAt ASC, id ASC")
    private List<PaymentStatusHistory> history = new ArrayList<>();

    protected Payment() {
    }

    public static Payment request(Long enrollmentId, Long studentId, BigDecimal amount, String method) {
        Objects.requireNonNull(amount, "amount");
        if (amount.signum() < 0) {
            throw new IllegalArgumentException("amount must not be negative");
        }
        Payment payment = new Payment();
        payment.enrollmentId = Objects.requireNonNull(enrollmentId, "enrollmentId");
        payment.studentId = Objects.requireNonNull(studentId, "studentId");
        payment.amount = amount.setScale(2, RoundingMode.HALF_UP);
        payment.currency = CURRENCY;
        payment.method = normalizeMethod(method);
        payment.createdAt = Instant.now();
        payment.status = PaymentStatus.PENDING;
        payment.record(PaymentStatus.PENDING, null);
        return payment;
    }

    public static Payment succeeded(Long enrollmentId, Long studentId, BigDecimal amount, String method) {
        Payment payment = request(enrollmentId, studentId, amount, method);
        payment.succeed();
        return payment;
    }

    public static Payment failed(Long enrollmentId, Long studentId, BigDecimal amount, String method, String reason) {
        Payment payment = request(enrollmentId, studentId, amount, method);
        payment.fail(reason);
        return payment;
    }

    public void succeed() {
        moveTo(PaymentStatus.SUCCEEDED, null);
    }

    public void fail(String reason) {
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("A failed payment needs a reason");
        }
        moveTo(PaymentStatus.FAILED, shorten(reason.trim()));
    }

    public static String normalizeMethod(String method) {
        if (method == null || method.isBlank()) {
            return DEFAULT_METHOD;
        }
        String normalized = method.trim().toUpperCase(Locale.ROOT);
        if (normalized.length() > MAX_METHOD_LENGTH) {
            throw new IllegalArgumentException("method must be at most " + MAX_METHOD_LENGTH + " characters");
        }
        return normalized;
    }

    private void moveTo(PaymentStatus target, String reason) {
        if (status != PaymentStatus.PENDING) {
            throw new BusinessRuleException("Payment " + (id != null ? id + " " : "")
                    + "cannot move from " + status + " to " + target);
        }
        status = target;
        failureReason = reason;
        record(target, reason);
    }

    private void record(PaymentStatus newStatus, String reason) {
        history.add(new PaymentStatusHistory(this, newStatus, Instant.now(), reason));
    }

    private static String shorten(String reason) {
        return reason.length() <= MAX_REASON_LENGTH ? reason : reason.substring(0, MAX_REASON_LENGTH);
    }

    public boolean isSucceeded() {
        return status == PaymentStatus.SUCCEEDED;
    }

    public boolean isOwnedBy(Long userId) {
        return studentId.equals(userId);
    }

    public Long getId() {
        return id;
    }

    public Long getEnrollmentId() {
        return enrollmentId;
    }

    public Long getStudentId() {
        return studentId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrency() {
        return currency;
    }

    public String getMethod() {
        return method;
    }

    public PaymentStatus getStatus() {
        return status;
    }

    public String getFailureReason() {
        return failureReason;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public List<PaymentStatusHistory> getHistory() {
        return Collections.unmodifiableList(history);
    }
}
