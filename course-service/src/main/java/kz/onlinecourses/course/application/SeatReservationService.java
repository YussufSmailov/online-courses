package kz.onlinecourses.course.application;

import java.util.Optional;
import kz.onlinecourses.course.domain.Course;
import kz.onlinecourses.course.domain.SeatRejectionReason;
import kz.onlinecourses.course.domain.SeatReservation;
import kz.onlinecourses.course.domain.SeatReservationStatus;
import kz.onlinecourses.course.persistence.CourseRepository;
import kz.onlinecourses.course.persistence.SeatReservationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SeatReservationService {

    private final CourseRepository courses;
    private final SeatReservationRepository reservations;

    public SeatReservationService(CourseRepository courses, SeatReservationRepository reservations) {
        this.courses = courses;
        this.reservations = reservations;
    }

    @Transactional
    public Optional<SeatOutcome> reserve(Long enrollmentId, Long courseId) {
        Optional<SeatReservation> existing = reservations.findById(enrollmentId);
        if (existing.isPresent()) {
            return replay(existing.get());
        }
        Optional<Course> found = courses.findById(courseId);
        if (found.isEmpty()) {
            return Optional.of(SeatOutcome.rejected(enrollmentId, courseId, SeatRejectionReason.NOT_PUBLISHED));
        }
        Course course = found.get();
        Optional<SeatRejectionReason> rejection = course.seatRejectionReason();
        if (rejection.isPresent()) {
            reservations.save(SeatReservation.rejected(enrollmentId, courseId, rejection.get()));
            return Optional.of(SeatOutcome.rejected(enrollmentId, courseId, rejection.get()));
        }
        course.reserveSeat();
        reservations.save(SeatReservation.reserved(enrollmentId, courseId));
        return Optional.of(SeatOutcome.reserved(enrollmentId, courseId));
    }

    @Transactional
    public boolean release(Long enrollmentId) {
        Optional<SeatReservation> found = reservations.findById(enrollmentId);
        if (found.isEmpty() || !found.get().release()) {
            return false;
        }
        Course course = courses.findById(found.get().getCourseId())
                .orElseThrow(() -> new IllegalStateException(
                        "Course " + found.get().getCourseId() + " of reservation " + enrollmentId + " is missing"));
        course.releaseSeat();
        return true;
    }

    private static Optional<SeatOutcome> replay(SeatReservation reservation) {
        if (reservation.getStatus() == SeatReservationStatus.RESERVED) {
            return Optional.of(SeatOutcome.reserved(reservation.getEnrollmentId(), reservation.getCourseId()));
        }
        if (reservation.getStatus() == SeatReservationStatus.REJECTED) {
            return Optional.of(SeatOutcome.rejected(reservation.getEnrollmentId(), reservation.getCourseId(),
                    reservation.getRejectionReason()));
        }
        return Optional.empty();
    }
}
