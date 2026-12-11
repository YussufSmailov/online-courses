package kz.onlinecourses.course.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.util.Objects;
import org.springframework.data.domain.Persistable;

@Entity
@Table(name = "seat_reservation")
public class SeatReservation implements Persistable<Long> {

    @Id
    @Column(name = "enrollment_id")
    private Long enrollmentId;

    @Column(name = "course_id", nullable = false, updatable = false)
    private Long courseId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SeatReservationStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "rejection_reason", length = 30, updatable = false)
    private SeatRejectionReason rejectionReason;

    @Transient
    private boolean isNew;

    protected SeatReservation() {
    }

    private SeatReservation(Long enrollmentId, Long courseId, SeatReservationStatus status,
                            SeatRejectionReason rejectionReason) {
        this.enrollmentId = Objects.requireNonNull(enrollmentId, "enrollmentId");
        this.courseId = Objects.requireNonNull(courseId, "courseId");
        this.status = status;
        this.rejectionReason = rejectionReason;
        this.isNew = true;
    }

    public static SeatReservation reserved(Long enrollmentId, Long courseId) {
        return new SeatReservation(enrollmentId, courseId, SeatReservationStatus.RESERVED, null);
    }

    public static SeatReservation rejected(Long enrollmentId, Long courseId, SeatRejectionReason reason) {
        return new SeatReservation(enrollmentId, courseId, SeatReservationStatus.REJECTED,
                Objects.requireNonNull(reason, "reason"));
    }

    public boolean release() {
        if (status != SeatReservationStatus.RESERVED) {
            return false;
        }
        status = SeatReservationStatus.RELEASED;
        return true;
    }

    @Override
    public Long getId() {
        return enrollmentId;
    }

    @Override
    public boolean isNew() {
        return isNew;
    }

    @PostLoad
    @PostPersist
    void markNotNew() {
        isNew = false;
    }

    public Long getEnrollmentId() {
        return enrollmentId;
    }

    public Long getCourseId() {
        return courseId;
    }

    public SeatReservationStatus getStatus() {
        return status;
    }

    public SeatRejectionReason getRejectionReason() {
        return rejectionReason;
    }
}
