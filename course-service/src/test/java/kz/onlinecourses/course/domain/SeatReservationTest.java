package kz.onlinecourses.course.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SeatReservationTest {

    @Test
    void reservedCanBeReleasedOnce() {
        SeatReservation reservation = SeatReservation.reserved(100L, 7L);

        assertThat(reservation.release()).isTrue();
        assertThat(reservation.getStatus()).isEqualTo(SeatReservationStatus.RELEASED);
        assertThat(reservation.release()).isFalse();
    }

    @Test
    void rejectedIsNeverReleased() {
        SeatReservation reservation = SeatReservation.rejected(100L, 7L, SeatRejectionReason.NOT_PUBLISHED);

        assertThat(reservation.release()).isFalse();
        assertThat(reservation.getStatus()).isEqualTo(SeatReservationStatus.REJECTED);
        assertThat(reservation.getRejectionReason()).isEqualTo(SeatRejectionReason.NOT_PUBLISHED);
    }

    @Test
    void newReservationIsNewForSpringData() {
        assertThat(SeatReservation.reserved(100L, 7L).isNew()).isTrue();
    }
}
