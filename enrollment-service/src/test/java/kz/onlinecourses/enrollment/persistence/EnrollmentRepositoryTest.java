package kz.onlinecourses.enrollment.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import kz.onlinecourses.enrollment.domain.Enrollment;
import kz.onlinecourses.enrollment.domain.Money;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class EnrollmentRepositoryTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    private static final Money PRICE = Money.of("25000", "KZT");

    @Autowired
    private EnrollmentRepository enrollments;

    @Test
    void migrationsAreAppliedAndSeedIsLoaded() {
        assertThat(enrollments.findByStudentId(1L, PageRequest.of(0, 10)).getTotalElements()).isEqualTo(3);
    }

    @Test
    void secondOpenEnrollmentOfSameStudentInSameCourseViolatesUniqueIndex() {
        enrollments.saveAndFlush(Enrollment.create(99L, 2L, PRICE));

        assertThatThrownBy(() -> enrollments.saveAndFlush(Enrollment.create(99L, 2L, PRICE)))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_enrollments_open_student_course");
    }
}
