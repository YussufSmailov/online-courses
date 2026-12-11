package kz.onlinecourses.course.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import kz.onlinecourses.course.domain.Course;
import kz.onlinecourses.course.domain.Money;
import kz.onlinecourses.course.domain.SeatRejectionReason;
import kz.onlinecourses.course.domain.SeatReservation;
import kz.onlinecourses.course.domain.SeatReservationStatus;
import kz.onlinecourses.course.persistence.CourseRepository;
import kz.onlinecourses.course.persistence.SeatReservationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SeatReservationServiceTest {

    private static final Long ENROLLMENT_ID = 100L;
    private static final Long COURSE_ID = 7L;

    @Mock
    private CourseRepository courses;

    @Mock
    private SeatReservationRepository reservations;

    private SeatReservationService service;

    @BeforeEach
    void setUp() {
        service = new SeatReservationService(courses, reservations);
    }

    private static Course publishedCourse(int capacity) {
        Course course = Course.draft("Java", null, "programming", 2L, Money.of("1", "KZT"), capacity);
        course.addLesson("Intro", 45);
        course.publish();
        return course;
    }

    private SeatReservation savedReservation() {
        ArgumentCaptor<SeatReservation> captor = ArgumentCaptor.forClass(SeatReservation.class);
        verify(reservations).save(captor.capture());
        return captor.getValue();
    }

    @Test
    void reservesSeatAndStoresReservation() {
        Course course = publishedCourse(2);
        when(reservations.findById(ENROLLMENT_ID)).thenReturn(Optional.empty());
        when(courses.findById(COURSE_ID)).thenReturn(Optional.of(course));

        Optional<SeatOutcome> outcome = service.reserve(ENROLLMENT_ID, COURSE_ID);

        assertThat(outcome).contains(SeatOutcome.reserved(ENROLLMENT_ID, COURSE_ID));
        assertThat(course.getReservedSeats()).isEqualTo(1);
        assertThat(savedReservation().getStatus()).isEqualTo(SeatReservationStatus.RESERVED);
    }

    @Test
    void fullCourseIsRejectedAndRemembered() {
        Course course = publishedCourse(1);
        course.reserveSeat();
        when(reservations.findById(ENROLLMENT_ID)).thenReturn(Optional.empty());
        when(courses.findById(COURSE_ID)).thenReturn(Optional.of(course));

        Optional<SeatOutcome> outcome = service.reserve(ENROLLMENT_ID, COURSE_ID);

        assertThat(outcome).contains(SeatOutcome.rejected(ENROLLMENT_ID, COURSE_ID, SeatRejectionReason.COURSE_FULL));
        assertThat(course.getReservedSeats()).isEqualTo(1);
        assertThat(savedReservation().getStatus()).isEqualTo(SeatReservationStatus.REJECTED);
    }

    @Test
    void draftCourseIsRejectedAsNotPublished() {
        Course draft = Course.draft("Java", null, "programming", 2L, Money.of("1", "KZT"), 5);
        when(reservations.findById(ENROLLMENT_ID)).thenReturn(Optional.empty());
        when(courses.findById(COURSE_ID)).thenReturn(Optional.of(draft));

        assertThat(service.reserve(ENROLLMENT_ID, COURSE_ID))
                .contains(SeatOutcome.rejected(ENROLLMENT_ID, COURSE_ID, SeatRejectionReason.NOT_PUBLISHED));
    }

    @Test
    void missingCourseIsRejectedWithoutSaving() {
        when(reservations.findById(ENROLLMENT_ID)).thenReturn(Optional.empty());
        when(courses.findById(COURSE_ID)).thenReturn(Optional.empty());

        assertThat(service.reserve(ENROLLMENT_ID, COURSE_ID))
                .contains(SeatOutcome.rejected(ENROLLMENT_ID, COURSE_ID, SeatRejectionReason.NOT_PUBLISHED));
        verify(reservations, never()).save(any());
    }

    @Test
    void duplicateEnrollmentCreatedRepeatsResultWithoutReservingAgain() {
        when(reservations.findById(ENROLLMENT_ID))
                .thenReturn(Optional.of(SeatReservation.reserved(ENROLLMENT_ID, COURSE_ID)));

        assertThat(service.reserve(ENROLLMENT_ID, COURSE_ID)).contains(SeatOutcome.reserved(ENROLLMENT_ID, COURSE_ID));
        verify(courses, never()).findById(any());
        verify(reservations, never()).save(any());
    }

    @Test
    void duplicateAfterRejectionRepeatsRejection() {
        when(reservations.findById(ENROLLMENT_ID)).thenReturn(Optional.of(
                SeatReservation.rejected(ENROLLMENT_ID, COURSE_ID, SeatRejectionReason.COURSE_FULL)));

        assertThat(service.reserve(ENROLLMENT_ID, COURSE_ID))
                .contains(SeatOutcome.rejected(ENROLLMENT_ID, COURSE_ID, SeatRejectionReason.COURSE_FULL));
        verify(courses, never()).findById(any());
    }

    @Test
    void enrollmentCreatedAfterReleaseDoesNothing() {
        SeatReservation released = SeatReservation.reserved(ENROLLMENT_ID, COURSE_ID);
        released.release();
        when(reservations.findById(ENROLLMENT_ID)).thenReturn(Optional.of(released));

        assertThat(service.reserve(ENROLLMENT_ID, COURSE_ID)).isEmpty();
        verify(courses, never()).findById(any());
    }

    @Test
    void releaseGivesSeatBack() {
        Course course = publishedCourse(2);
        course.reserveSeat();
        SeatReservation reservation = SeatReservation.reserved(ENROLLMENT_ID, COURSE_ID);
        when(reservations.findById(ENROLLMENT_ID)).thenReturn(Optional.of(reservation));
        when(courses.findById(COURSE_ID)).thenReturn(Optional.of(course));

        assertThat(service.release(ENROLLMENT_ID)).isTrue();
        assertThat(course.getReservedSeats()).isZero();
        assertThat(reservation.getStatus()).isEqualTo(SeatReservationStatus.RELEASED);
    }

    @Test
    void secondReleaseDoesNothing() {
        SeatReservation reservation = SeatReservation.reserved(ENROLLMENT_ID, COURSE_ID);
        reservation.release();
        when(reservations.findById(ENROLLMENT_ID)).thenReturn(Optional.of(reservation));

        assertThat(service.release(ENROLLMENT_ID)).isFalse();
        verify(courses, never()).findById(any());
    }

    @Test
    void releaseOfRejectedOrUnknownDoesNothing() {
        when(reservations.findById(ENROLLMENT_ID)).thenReturn(Optional.of(
                SeatReservation.rejected(ENROLLMENT_ID, COURSE_ID, SeatRejectionReason.COURSE_FULL)));
        when(reservations.findById(200L)).thenReturn(Optional.empty());

        assertThat(service.release(ENROLLMENT_ID)).isFalse();
        assertThat(service.release(200L)).isFalse();
        verify(courses, never()).findById(any());
    }
}
