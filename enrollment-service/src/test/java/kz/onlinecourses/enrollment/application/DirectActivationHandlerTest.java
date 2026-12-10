package kz.onlinecourses.enrollment.application;

import static org.assertj.core.api.Assertions.assertThat;

import kz.onlinecourses.enrollment.domain.Enrollment;
import kz.onlinecourses.enrollment.domain.EnrollmentStatus;
import kz.onlinecourses.enrollment.domain.Money;
import org.junit.jupiter.api.Test;

class DirectActivationHandlerTest {

    @Test
    void reservedSeatMakesEnrollmentActive() {
        Enrollment enrollment = Enrollment.create(1L, 10L, Money.of("25000", "KZT"));

        new DirectActivationHandler().onSeatReserved(enrollment);

        assertThat(enrollment.getStatus()).isEqualTo(EnrollmentStatus.ACTIVE);
    }
}
