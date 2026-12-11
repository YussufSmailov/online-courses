package kz.onlinecourses.enrollment.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;
import kz.onlinecourses.common.events.EnrollmentCancelled;
import kz.onlinecourses.common.events.EnrollmentCompleted;
import kz.onlinecourses.common.events.EnrollmentCreated;
import kz.onlinecourses.common.error.BusinessRuleException;
import kz.onlinecourses.common.error.ConflictException;
import kz.onlinecourses.common.error.ForbiddenOperationException;
import kz.onlinecourses.common.error.NotFoundException;
import kz.onlinecourses.common.security.CurrentUser;
import kz.onlinecourses.enrollment.domain.Enrollment;
import kz.onlinecourses.enrollment.domain.EnrollmentStatus;
import kz.onlinecourses.enrollment.domain.Money;
import kz.onlinecourses.enrollment.persistence.EnrollmentRepository;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
class EnrollmentServiceTest {

    private static final Long STUDENT_ID = 1L;
    private static final Long COURSE_ID = 10L;
    private static final Long ENROLLMENT_ID = 100L;
    private static final Money PRICE = Money.of("25000", "KZT");

    @Mock
    private EnrollmentRepository enrollments;

    @Mock
    private CourseCatalog courseCatalog;

    @Mock
    private CurrentUser currentUser;

    @Mock
    private ApplicationEventPublisher events;

    @Mock
    private EnrollmentMetrics metrics;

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

    private void givenCallerIsOwnerOrAdmin() {
        when(currentUser.isOwnerOrAdmin(STUDENT_ID)).thenReturn(true);
    }

    private void givenCallerIsStranger() {
        when(currentUser.isOwnerOrAdmin(STUDENT_ID)).thenReturn(false);
    }

    @Nested
    class Enroll {

        @Test
        void createsPendingEnrollmentWithCoursePrice() {
            givenNoOpenEnrollment();
            when(courseCatalog.getCourse(COURSE_ID)).thenReturn(course("PUBLISHED"));
            when(enrollments.save(any(Enrollment.class))).thenAnswer(call -> call.getArgument(0));

            Enrollment enrollment = service.enroll(STUDENT_ID, COURSE_ID, null);

            assertThat(enrollment.getStudentId()).isEqualTo(STUDENT_ID);
            assertThat(enrollment.getCourseId()).isEqualTo(COURSE_ID);
            assertThat(enrollment.getPrice()).isEqualTo(PRICE);
            assertThat(enrollment.getStatus()).isEqualTo(EnrollmentStatus.PENDING);
            verify(enrollments).save(enrollment);
            verify(metrics).enrollmentCreated();
        }

        @Test
        void publishesEnrollmentCreatedForKafka() {
            givenNoOpenEnrollment();
            when(courseCatalog.getCourse(COURSE_ID)).thenReturn(course("PUBLISHED"));
            when(enrollments.save(any(Enrollment.class))).thenAnswer(call -> call.getArgument(0));

            service.enroll(STUDENT_ID, COURSE_ID, null);

            ArgumentCaptor<IntegrationEvent> sent = ArgumentCaptor.forClass(IntegrationEvent.class);
            verify(events).publishEvent(sent.capture());
            assertThat(sent.getValue().payload()).isInstanceOfSatisfying(EnrollmentCreated.class, created -> {
                assertThat(created.studentId()).isEqualTo(STUDENT_ID);
                assertThat(created.courseId()).isEqualTo(COURSE_ID);
                assertThat(created.price()).isEqualByComparingTo("25000");
                assertThat(created.eventId()).isNotNull();
            });
        }

        @Test
        void secondOpenEnrollmentOnSameCourseIsConflict() {
            when(enrollments.existsByStudentIdAndCourseIdAndStatusIn(STUDENT_ID, COURSE_ID, EnrollmentStatus.OPEN))
                    .thenReturn(true);

            assertThatThrownBy(() -> service.enroll(STUDENT_ID, COURSE_ID, null))
                    .isInstanceOf(ConflictException.class)
                    .hasMessageContaining("already have an open enrollment");

            // Refused before the HTTP call and before any write.
            verifyNoInteractions(courseCatalog, events, metrics);
            verify(enrollments, never()).save(any());
        }

        @Test
        void duplicateCheckLooksOnlyAtOpenStatuses() {
            // Closed enrollments (CANCELLED, COMPLETED) must not block a new one:
            // the repository is asked only about PENDING, AWAITING_PAYMENT and ACTIVE.
            givenNoOpenEnrollment();
            when(courseCatalog.getCourse(COURSE_ID)).thenReturn(course("PUBLISHED"));
            when(enrollments.save(any(Enrollment.class))).thenAnswer(call -> call.getArgument(0));

            service.enroll(STUDENT_ID, COURSE_ID, null);

            verify(enrollments).existsByStudentIdAndCourseIdAndStatusIn(STUDENT_ID, COURSE_ID, EnrollmentStatus.OPEN);
            assertThat(EnrollmentStatus.OPEN).containsExactlyInAnyOrder(
                    EnrollmentStatus.PENDING, EnrollmentStatus.AWAITING_PAYMENT, EnrollmentStatus.ACTIVE);
        }

        @Test
        void courseThatIsNotPublishedIsRefused() {
            givenNoOpenEnrollment();
            when(courseCatalog.getCourse(COURSE_ID)).thenReturn(course("DRAFT"));

            assertThatThrownBy(() -> service.enroll(STUDENT_ID, COURSE_ID, null))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("not open for enrollment");
            verify(enrollments, never()).save(any());
        }

        @Test
        void unknownCourseIsNotFound() {
            givenNoOpenEnrollment();
            when(courseCatalog.getCourse(COURSE_ID)).thenThrow(NotFoundException.of("Course", COURSE_ID));

            assertThatThrownBy(() -> service.enroll(STUDENT_ID, COURSE_ID, null))
                    .isInstanceOf(NotFoundException.class);
            verify(enrollments, never()).save(any());
        }
    }

    @Nested
    class Cancel {

        @Test
        void ownerOrAdminCancels_andSeatIsReleasedThroughKafka() {
            Enrollment enrollment = givenStoredEnrollment();
            givenCallerIsOwnerOrAdmin();

            service.cancel(ENROLLMENT_ID, "Changed my mind");

            assertThat(enrollment.getStatus()).isEqualTo(EnrollmentStatus.CANCELLED);
            assertThat(enrollment.getHistory().getLast().getReason()).isEqualTo("Changed my mind");
            ArgumentCaptor<IntegrationEvent> sent = ArgumentCaptor.forClass(IntegrationEvent.class);
            verify(events).publishEvent(sent.capture());
            assertThat(sent.getValue().payload()).isInstanceOf(EnrollmentCancelled.class);
            verify(metrics).enrollmentCancelled(EnrollmentMetrics.CancelReason.USER);
        }

        @Test
        void strangerCannotCancel() {
            Enrollment enrollment = givenStoredEnrollment();
            givenCallerIsStranger();

            assertThatThrownBy(() -> service.cancel(ENROLLMENT_ID, null))
                    .isInstanceOf(ForbiddenOperationException.class);
            assertThat(enrollment.getStatus()).isEqualTo(EnrollmentStatus.PENDING);
            verifyNoInteractions(events);
        }

        @Test
        void alreadyCancelledEnrollmentIsRefusedByDomain() {
            Enrollment enrollment = givenStoredEnrollment();
            givenCallerIsOwnerOrAdmin();
            enrollment.cancel(null);

            assertThatThrownBy(() -> service.cancel(ENROLLMENT_ID, null))
                    .isInstanceOf(BusinessRuleException.class);
        }

        @Test
        void unknownEnrollmentIsNotFound() {
            when(enrollments.findById(ENROLLMENT_ID)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.cancel(ENROLLMENT_ID, null))
                    .isInstanceOf(NotFoundException.class)
                    .hasMessage("Enrollment 100 not found");
        }
    }

    @Nested
    class Complete {

        @Test
        void activeEnrollmentIsCompleted() {
            Enrollment enrollment = givenStoredEnrollment();
            givenCallerIsOwnerOrAdmin();
            enrollment.confirm();

            Enrollment result = service.complete(ENROLLMENT_ID);

            assertThat(result.getStatus()).isEqualTo(EnrollmentStatus.COMPLETED);
            ArgumentCaptor<IntegrationEvent> sent = ArgumentCaptor.forClass(IntegrationEvent.class);
            verify(events).publishEvent(sent.capture());
            assertThat(sent.getValue().payload()).isInstanceOf(EnrollmentCompleted.class);
        }

        @Test
        void pendingEnrollmentCannotBeCompleted() {
            givenStoredEnrollment();
            givenCallerIsOwnerOrAdmin();

            assertThatThrownBy(() -> service.complete(ENROLLMENT_ID))
                    .isInstanceOf(BusinessRuleException.class);
        }

        @Test
        void strangerCannotComplete() {
            Enrollment enrollment = givenStoredEnrollment();
            givenCallerIsStranger();
            enrollment.confirm();

            assertThatThrownBy(() -> service.complete(ENROLLMENT_ID))
                    .isInstanceOf(ForbiddenOperationException.class);
            assertThat(enrollment.getStatus()).isEqualTo(EnrollmentStatus.ACTIVE);
        }
    }

    @Nested
    class Read {

        @Test
        void ownerOrAdminSeesEnrollment() {
            Enrollment enrollment = givenStoredEnrollment();
            givenCallerIsOwnerOrAdmin();

            assertThat(service.get(ENROLLMENT_ID)).isSameAs(enrollment);
        }

        @Test
        void strangerCannotSeeEnrollment() {
            givenStoredEnrollment();
            givenCallerIsStranger();

            assertThatThrownBy(() -> service.get(ENROLLMENT_ID)).isInstanceOf(ForbiddenOperationException.class);
        }

        @Test
        void strangerCannotSeeHistory() {
            Enrollment enrollment = Enrollment.create(STUDENT_ID, COURSE_ID, PRICE);
            when(enrollments.findWithHistoryById(ENROLLMENT_ID)).thenReturn(Optional.of(enrollment));
            givenCallerIsStranger();

            assertThatThrownBy(() -> service.history(ENROLLMENT_ID)).isInstanceOf(ForbiddenOperationException.class);
        }
    }

    @Test
    void historyOfUnknownEnrollmentIsNotFound() {
        when(enrollments.findWithHistoryById(ENROLLMENT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.history(ENROLLMENT_ID)).isInstanceOf(NotFoundException.class);
    }
}
