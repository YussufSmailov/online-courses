package kz.onlinecourses.course.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import kz.onlinecourses.common.error.BusinessRuleException;
import kz.onlinecourses.common.error.NotFoundException;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class CourseTest {

    private static final Long TEACHER_ID = 2L;

    private static Course draftCourse(int capacity) {
        return Course.draft("Java", "Basics", "programming", TEACHER_ID, Money.of("25000", "KZT"), capacity);
    }

    private static Course publishedCourse(int capacity) {
        Course course = draftCourse(capacity);
        course.addLesson("Intro", 45);
        course.publish();
        return course;
    }

    @Test
    void newCourseIsDraftWithNoReservedSeats() {
        Course course = draftCourse(10);

        assertThat(course.getStatus()).isEqualTo(CourseStatus.DRAFT);
        assertThat(course.getReservedSeats()).isZero();
        assertThat(course.availableSeats()).isEqualTo(10);
        assertThat(course.isOwnedBy(TEACHER_ID)).isTrue();
    }

    @Nested
    class Publish {

        @Test
        void publishesCourseWithLessons() {
            Course course = draftCourse(10);
            course.addLesson("Intro", 45);

            course.publish();

            assertThat(course.getStatus()).isEqualTo(CourseStatus.PUBLISHED);
        }

        @Test
        void rejectsCourseWithoutLessons() {
            Course course = draftCourse(10);

            assertThatThrownBy(course::publish)
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("without lessons");
            assertThat(course.getStatus()).isEqualTo(CourseStatus.DRAFT);
        }

        @Test
        void rejectsAlreadyPublishedCourse() {
            Course course = publishedCourse(10);

            assertThatThrownBy(course::publish)
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("already published");
        }

        @Test
        void rejectsArchivedCourse() {
            Course course = draftCourse(10);
            course.addLesson("Intro", 45);
            ReflectionTestUtils.setField(course, "status", CourseStatus.ARCHIVED);

            assertThatThrownBy(course::publish).isInstanceOf(BusinessRuleException.class);
        }
    }

    @Nested
    class ReserveSeat {

        @Test
        void reservesSeatInPublishedCourse() {
            Course course = publishedCourse(2);

            course.reserveSeat();

            assertThat(course.getReservedSeats()).isEqualTo(1);
            assertThat(course.availableSeats()).isEqualTo(1);
        }

        @Test
        void rejectsDraftCourse() {
            Course course = draftCourse(10);

            assertThatThrownBy(course::reserveSeat)
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("published");
            assertThat(course.getReservedSeats()).isZero();
        }

        @Test
        void rejectsWhenNoSeatsLeft() {
            Course course = publishedCourse(1);
            course.reserveSeat();

            assertThatThrownBy(course::reserveSeat)
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("No seats left");
            assertThat(course.getReservedSeats()).isEqualTo(1);
        }

        @Test
        void releasedSeatCanBeReservedAgain() {
            Course course = publishedCourse(1);
            course.reserveSeat();

            course.releaseSeat();
            course.reserveSeat();

            assertThat(course.getReservedSeats()).isEqualTo(1);
        }

        @Test
        void rejectionReasonExplainsWhyNoSeat() {
            Course full = publishedCourse(1);
            full.reserveSeat();

            assertThat(draftCourse(5).seatRejectionReason()).contains(SeatRejectionReason.NOT_PUBLISHED);
            assertThat(full.seatRejectionReason()).contains(SeatRejectionReason.COURSE_FULL);
            assertThat(publishedCourse(1).seatRejectionReason()).isEmpty();
        }

        @Test
        void releaseRejectsWhenNothingReserved() {
            Course course = publishedCourse(1);

            assertThatThrownBy(course::releaseSeat).isInstanceOf(BusinessRuleException.class);
        }
    }

    @Nested
    class Update {

        @Test
        void rejectsCapacityBelowReservedSeats() {
            Course course = publishedCourse(3);
            course.reserveSeat();
            course.reserveSeat();

            assertThatThrownBy(() -> course.update("Java", null, "programming", Money.of("1", "KZT"), 1))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("Capacity");
            assertThat(course.getCapacity()).isEqualTo(3);
        }

        @Test
        void changesDetails() {
            Course course = draftCourse(3);

            course.update("Java 21", "New", "backend", Money.of("30000", "KZT"), 5);

            assertThat(course.getTitle()).isEqualTo("Java 21");
            assertThat(course.getCategory()).isEqualTo("backend");
            assertThat(course.getPrice()).isEqualTo(Money.of("30000.00", "KZT"));
            assertThat(course.getCapacity()).isEqualTo(5);
        }
    }

    @Nested
    class Lessons {

        @Test
        void assignsNextPosition() {
            Course course = draftCourse(10);

            Lesson first = course.addLesson("One", 30);
            Lesson second = course.addLesson("Two", 30);

            assertThat(first.getPosition()).isEqualTo(1);
            assertThat(second.getPosition()).isEqualTo(2);
        }

        @Test
        void cannotRemoveLastLessonOfPublishedCourse() {
            Course course = publishedCourse(10);
            Lesson only = course.getLessons().get(0);
            ReflectionTestUtils.setField(only, "id", 1L);

            assertThatThrownBy(() -> course.removeLesson(1L)).isInstanceOf(BusinessRuleException.class);
            assertThat(course.getLessons()).hasSize(1);
        }

        @Test
        void removingUnknownLessonIsNotFound() {
            Course course = draftCourse(10);

            assertThatThrownBy(() -> course.removeLesson(99L)).isInstanceOf(NotFoundException.class);
        }
    }
}
