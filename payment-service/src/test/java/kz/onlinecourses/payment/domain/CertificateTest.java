package kz.onlinecourses.payment.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class CertificateTest {

    @Test
    void numberIsYearAndPaddedEnrollmentId() {
        Certificate certificate = Certificate.issue(5L, 1L, 3L, Instant.parse("2026-12-11T10:00:00Z"));

        assertThat(certificate.getNumber()).isEqualTo("OC-2026-000005");
        assertThat(certificate.getEnrollmentId()).isEqualTo(5L);
        assertThat(certificate.getStudentId()).isEqualTo(1L);
        assertThat(certificate.getCourseId()).isEqualTo(3L);
    }

    @Test
    void sameEventGivesTheSameNumber() {
        Instant at = Instant.parse("2026-01-01T00:00:00Z");

        assertThat(Certificate.issue(42L, 1L, 3L, at).getNumber())
                .isEqualTo(Certificate.issue(42L, 1L, 3L, at).getNumber());
    }

    @Test
    void idsAreRequired() {
        assertThatThrownBy(() -> Certificate.issue(null, 1L, 3L, Instant.now()))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void ownership() {
        Certificate certificate = Certificate.issue(5L, 1L, 3L, Instant.now());

        assertThat(certificate.isOwnedBy(1L)).isTrue();
        assertThat(certificate.isOwnedBy(9L)).isFalse();
    }
}
