package kz.onlinecourses.course.persistence;

import kz.onlinecourses.course.domain.SeatReservation;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SeatReservationRepository extends JpaRepository<SeatReservation, Long> {
}
