package kz.onlinecourses.enrollment.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * One step in the life of an {@link Enrollment}: "at changedAt it became status, because reason".
 *
 * <p>Part of the Enrollment aggregate: only the enrollment creates entries (the constructor is
 * package-private), and an entry is never changed afterwards (no setters, all columns
 * updatable = false). It is an append-only audit log.
 */
@Entity
@Table(name = "enrollment_status_history")
public class EnrollmentStatusHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "enrollment_id", nullable = false, updatable = false)
    private Enrollment enrollment;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private EnrollmentStatus status;

    @Column(name = "changed_at", nullable = false, updatable = false)
    private Instant changedAt;

    /** Optional, e.g. the cancel reason. Null when there is nothing to explain. */
    @Column(length = Enrollment.MAX_REASON_LENGTH, updatable = false)
    private String reason;

    protected EnrollmentStatusHistory() {
        // for JPA
    }

    EnrollmentStatusHistory(Enrollment enrollment, EnrollmentStatus status, Instant changedAt, String reason) {
        this.enrollment = enrollment;
        this.status = status;
        this.changedAt = changedAt;
        this.reason = reason;
    }

    public Long getId() {
        return id;
    }

    public EnrollmentStatus getStatus() {
        return status;
    }

    public Instant getChangedAt() {
        return changedAt;
    }

    public String getReason() {
        return reason;
    }
}
