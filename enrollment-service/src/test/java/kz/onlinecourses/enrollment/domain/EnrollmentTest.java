package kz.onlinecourses.enrollment.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.function.Consumer;
import kz.onlinecourses.common.error.BusinessRuleException;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class EnrollmentTest {

    private static final Long STUDENT_ID = 1L;
    private static final Long COURSE_ID = 10L;

    private static Enrollment newEnrollment() {
        return Enrollment.create(STUDENT_ID, COURSE_ID, Money.of("25000", "KZT"));
    }

    /** Brings a new enrollment into the given status by the allowed path. */
    private static Enrollment enrollmentIn(EnrollmentStatus status) {
        Enrollment enrollment = newEnrollment();
        switch (status) {
            case PENDING -> { }
            case AWAITING_PAYMENT -> enrollment.awaitPayment();
            case ACTIVE -> enrollment.confirm();
            case CANCELLED -> enrollment.cancel("test");
            case COMPLETED -> {
                enrollment.confirm();
                enrollment.complete();
            }
        }
        return enrollment;
    }

    private static void assertRefused(Enrollment enrollment, Consumer<Enrollment> transition) {
        EnrollmentStatus before = enrollment.getStatus();
        int historySize = enrollment.getHistory().size();

        assertThatThrownBy(() -> transition.accept(enrollment))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("cannot change status from " + before);

        // A refused transition changes nothing.
        assertThat(enrollment.getStatus()).isEqualTo(before);
        assertThat(enrollment.getHistory()).hasSize(historySize);
    }

    @Test
    void newEnrollmentIsPendingWithOneHistoryEntry() {
        Enrollment enrollment = newEnrollment();

        assertThat(enrollment.getStatus()).isEqualTo(EnrollmentStatus.PENDING);
        assertThat(enrollment.isOpen()).isTrue();
        assertThat(enrollment.isOwnedBy(STUDENT_ID)).isTrue();
        assertThat(enrollment.getCreatedAt()).isNotNull();
        assertThat(enrollment.getHistory())
                .singleElement()
                .satisfies(entry -> {
                    assertThat(entry.getStatus()).isEqualTo(EnrollmentStatus.PENDING);
                    assertThat(entry.getChangedAt()).isEqualTo(enrollment.getCreatedAt());
                });
    }

    @Nested
    class AllowedTransitions {

        @Test
        void fullPathWithPaymentIsWrittenToHistory() {
            Enrollment enrollment = newEnrollment();

            enrollment.awaitPayment();
            enrollment.confirm();
            enrollment.complete();

            assertThat(enrollment.getStatus()).isEqualTo(EnrollmentStatus.COMPLETED);
            assertThat(enrollment.isOpen()).isFalse();
            assertThat(enrollment.getHistory())
                    .extracting(EnrollmentStatusHistory::getStatus)
                    .containsExactly(EnrollmentStatus.PENDING, EnrollmentStatus.AWAITING_PAYMENT,
                            EnrollmentStatus.ACTIVE, EnrollmentStatus.COMPLETED);
        }

        @Test
        void pendingCanBeConfirmedWithoutPaymentStep() {
            Enrollment enrollment = newEnrollment();

            enrollment.confirm();

            assertThat(enrollment.getStatus()).isEqualTo(EnrollmentStatus.ACTIVE);
        }

        @ParameterizedTest
        @EnumSource(value = EnrollmentStatus.class, names = {"PENDING", "AWAITING_PAYMENT", "ACTIVE"})
        void openEnrollmentCanBeCancelledAndReasonIsKept(EnrollmentStatus from) {
            Enrollment enrollment = enrollmentIn(from);

            enrollment.cancel("  Changed my mind  ");

            assertThat(enrollment.getStatus()).isEqualTo(EnrollmentStatus.CANCELLED);
            EnrollmentStatusHistory last = enrollment.getHistory().getLast();
            assertThat(last.getStatus()).isEqualTo(EnrollmentStatus.CANCELLED);
            assertThat(last.getReason()).isEqualTo("Changed my mind");
        }

        @Test
        void blankReasonIsStoredAsNull() {
            Enrollment enrollment = newEnrollment();

            enrollment.cancel("   ");

            assertThat(enrollment.getHistory().getLast().getReason()).isNull();
        }
    }

    @Nested
    class RefusedTransitions {

        @ParameterizedTest
        @EnumSource(value = EnrollmentStatus.class, names = {"CANCELLED", "COMPLETED"})
        void closedEnrollmentCannotChangeAnyMore(EnrollmentStatus from) {
            assertRefused(enrollmentIn(from), Enrollment::confirm);
            assertRefused(enrollmentIn(from), e -> e.cancel("again"));
            assertRefused(enrollmentIn(from), Enrollment::complete);
            assertRefused(enrollmentIn(from), Enrollment::awaitPayment);
        }

        @ParameterizedTest
        @EnumSource(value = EnrollmentStatus.class, names = {"PENDING", "AWAITING_PAYMENT"})
        void onlyActiveEnrollmentCanBeCompleted(EnrollmentStatus from) {
            assertRefused(enrollmentIn(from), Enrollment::complete);
        }

        @Test
        void activeEnrollmentCannotBeConfirmedTwice() {
            assertRefused(enrollmentIn(EnrollmentStatus.ACTIVE), Enrollment::confirm);
        }

        @ParameterizedTest
        @EnumSource(value = EnrollmentStatus.class, names = {"AWAITING_PAYMENT", "ACTIVE"})
        void onlyPendingEnrollmentCanStartWaitingForPayment(EnrollmentStatus from) {
            assertRefused(enrollmentIn(from), Enrollment::awaitPayment);
        }

        @Test
        void tooLongReasonIsRefused() {
            Enrollment enrollment = newEnrollment();
            String reason = "x".repeat(Enrollment.MAX_REASON_LENGTH + 1);

            assertThatThrownBy(() -> enrollment.cancel(reason)).isInstanceOf(IllegalArgumentException.class);
            assertThat(enrollment.getStatus()).isEqualTo(EnrollmentStatus.PENDING);
        }
    }
}
