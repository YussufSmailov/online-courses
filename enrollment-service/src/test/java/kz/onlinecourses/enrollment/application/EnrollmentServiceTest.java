package kz.onlinecourses.enrollment.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;
import kz.onlinecourses.common.error.BusinessRuleException;
import kz.onlinecourses.common.error.ConflictException;
import kz.onlinecourses.common.error.ForbiddenOperationException;
import kz.onlinecourses.common.error.NotFoundException;
import kz.onlinecourses.enrollment.domain.Enrollment;
import kz.onlinecourses.enrollment.domain.EnrollmentStatus;
import kz.onlinecourses.enrollment.domain.Money;
import kz.onlinecourses.enrollment.persistence.EnrollmentRepository;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** EnrollmentService without Spring and without a database: repository and course catalog are mocks. */
@ExtendWith(MockitoExtension.class)
class EnrollmentServiceTest {

    private static final Long STUDENT_ID = 1L;
    private static final Long OTHER_USER_ID = 2L;
    private static final Long COURSE_ID = 10L;
    private static final Long ENROLLMENT_ID = 100L;
    private static final Money PRICE = Money.of("25000", "KZT");

    @Mock
    private EnrollmentRepository enrollments;

    @Mock
    private CourseCatalog courseCatalog;

    @InjectMocks
    private EnrollmentService service;

    private static CourseSnapshot course(String status) {
        return new CourseSnapshot(COURSE_ID, "Java Fundamentals", status, PRICE);
    }

    private void givenNoOpenEnrollment() {
        when(enrollments.existsByStudentIdAndCourseIdAndStatusIn(STUDENT_ID, COURSE_ID, EnrollmentStatus.OPEN))
                .thenReturn(false);
    }

    private Enrollment givenStoredEnrollment() {
        Enrollment enrollment = Enrollment.create(STUDENT_ID, COURSE_ID, PRICE);
        when(enrollments.findById(ENROLLMENT_ID)).thenReturn(Optional.of(enrollment));
        return enrollment;
    }

    @Nested
    class Enroll {

        @Test
        void createsPendingEnrollmentWithCoursePrice() {
            givenNoOpenEnrollment();
            when(courseCatalog.getCourse(COURSE_ID)).thenReturn(course("PUBLISHED"));
            when(enrollments.save(any(Enrollment.class))).thenAnswer(call -> call.getArgument(0));

            Enrollment enrollment = service.enroll(STUDENT_ID, COURSE_ID);

            assertThat(enrollment.getStudentId()).isEqualTo(STUDENT_ID);
            assertThat(enrollment.getCourseId()).isEqualTo(COURSE_ID);
            assertThat(enrollment.getPrice()).isEqualTo(PRICE);
            assertThat(enrollment.getStatus()).isEqualTo(EnrollmentStatus.PENDING);
            verify(enrollments).save(enrollment);
        }

        @Test
        void secondOpenEnrollmentOnSameCourseIsConflict() {
            when(enrollments.existsByStudentIdAndCourseIdAndStatusIn(STUDENT_ID, COURSE_ID, EnrollmentStatus.OPEN))
                    .thenReturn(true);

            assertThatThrownBy(() -> service.enroll(STUDENT_ID, COURSE_ID))
                    .isInstanceOf(ConflictException.class)
                    .hasMessageContaining("already have an open enrollment");

            // Refused before the HTTP call and before any write.
            verifyNoInteractions(courseCatalog);
            verify(enrollments, never()).save(any());
        }

        @Test
        void duplicateCheckLooksOnlyAtOpenStatuses() {
            // Closed enrollments (CANCELLED, COMPLETED) must not block a new one:
            // the repository is asked only about PENDING, AWAITING_PAYMENT and ACTIVE.
            givenNoOpenEnrollment();
            when(courseCatalog.getCourse(COURSE_ID)).thenReturn(course("PUBLISHED"));
            when(enrollments.save(any(Enrollment.class))).thenAnswer(call -> call.getArgument(0));

            service.enroll(STUDENT_ID, COURSE_ID);

            verify(enrollments).existsByStudentIdAndCourseIdAndStatusIn(STUDENT_ID, COURSE_ID, EnrollmentStatus.OPEN);
            assertThat(EnrollmentStatus.OPEN).containsExactlyInAnyOrder(
                    EnrollmentStatus.PENDING, EnrollmentStatus.AWAITING_PAYMENT, EnrollmentStatus.ACTIVE);
        }

        @Test
        void courseThatIsNotPublishedIsRefused() {
            givenNoOpenEnrollment();
            when(courseCatalog.getCourse(COURSE_ID)).thenReturn(course("DRAFT"));

            assertThatThrownBy(() -> service.enroll(STUDENT_ID, COURSE_ID))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("not open for enrollment");
            verify(enrollments, never()).save(any());
        }

        @Test
        void unknownCourseIsNotFound() {
            givenNoOpenEnrollment();
            when(courseCatalog.getCourse(COURSE_ID)).thenThrow(NotFoundException.of("Course", COURSE_ID));

            assertThatThrownBy(() -> service.enroll(STUDENT_ID, COURSE_ID))
                    .isInstanceOf(NotFoundException.class);
            verify(enrollments, never()).save(any());
        }
    }

    @Nested
    class Cancel {

        @Test
        void studentCancelsOwnEnrollment() {
            Enrollment enrollment = givenStoredEnrollment();

            service.cancel(ENROLLMENT_ID, "Changed my mind", STUDENT_ID);

            assertThat(enrollment.getStatus()).isEqualTo(EnrollmentStatus.CANCELLED);
            assertThat(enrollment.getHistory().getLast().getReason()).isEqualTo("Changed my mind");
        }

        @Test
        void otherUserCannotCancel() {
            Enrollment enrollment = givenStoredEnrollment();

            assertThatThrownBy(() -> service.cancel(ENROLLMENT_ID, null, OTHER_USER_ID))
                    .isInstanceOf(ForbiddenOperationException.class);
            assertThat(enrollment.getStatus()).isEqualTo(EnrollmentStatus.PENDING);
        }

        @Test
        void alreadyCancelledEnrollmentIsRefusedByDomain() {
            Enrollment enrollment = givenStoredEnrollment();
            enrollment.cancel(null);

            assertThatThrownBy(() -> service.cancel(ENROLLMENT_ID, null, STUDENT_ID))
                    .isInstanceOf(BusinessRuleException.class);
        }

        @Test
        void unknownEnrollmentIsNotFound() {
            when(enrollments.findById(ENROLLMENT_ID)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.cancel(ENROLLMENT_ID, null, STUDENT_ID))
                    .isInstanceOf(NotFoundException.class)
                    .hasMessage("Enrollment 100 not found");
        }
    }

    @Nested
    class Complete {

        @Test
        void activeEnrollmentIsCompleted() {
            Enrollment enrollment = givenStoredEnrollment();
            enrollment.confirm();

            Enrollment result = service.complete(ENROLLMENT_ID, STUDENT_ID);

            assertThat(result.getStatus()).isEqualTo(EnrollmentStatus.COMPLETED);
        }

        @Test
        void pendingEnrollmentCannotBeCompleted() {
            givenStoredEnrollment();

            assertThatThrownBy(() -> service.complete(ENROLLMENT_ID, STUDENT_ID))
                    .isInstanceOf(BusinessRuleException.class);
        }

        @Test
        void otherUserCannotComplete() {
            Enrollment enrollment = givenStoredEnrollment();
            enrollment.confirm();

            assertThatThrownBy(() -> service.complete(ENROLLMENT_ID, OTHER_USER_ID))
                    .isInstanceOf(ForbiddenOperationException.class);
            assertThat(enrollment.getStatus()).isEqualTo(EnrollmentStatus.ACTIVE);
        }
    }

    @Test
    void historyOfUnknownEnrollmentIsNotFound() {
        when(enrollments.findWithHistoryById(ENROLLMENT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.history(ENROLLMENT_ID)).isInstanceOf(NotFoundException.class);
    }
}
