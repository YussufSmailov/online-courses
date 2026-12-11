package kz.onlinecourses.payment.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.math.BigDecimal;
import java.time.Instant;
import kz.onlinecourses.payment.domain.Certificate;
import kz.onlinecourses.payment.domain.Payment;
import kz.onlinecourses.payment.domain.PaymentStatus;
import kz.onlinecourses.payment.domain.PaymentStatusHistory;
import kz.onlinecourses.payment.support.PostgresContainerConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Testcontainers;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(PostgresContainerConfiguration.class)
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class PaymentRepositoryTest {

    @Autowired
    private PaymentRepository payments;

    @Autowired
    private CertificateRepository certificates;

    @Test
    void seedIsLoaded() {
        assertThat(payments.findByStudentId(1L, PageRequest.of(0, 10)).getTotalElements()).isEqualTo(2);
        assertThat(payments.findByEnrollmentId(3L)).get()
                .extracting(Payment::getStatus).isEqualTo(PaymentStatus.SUCCEEDED);
        assertThat(certificates.findByNumber("OC-2026-000003")).isPresent();
    }

    @Test
    void secondPaymentForTheSameEnrollmentViolatesTheUniqueKey() {
        payments.saveAndFlush(Payment.succeeded(1000L, 7L, new BigDecimal("100"), "CARD"));

        assertThatThrownBy(() -> payments.saveAndFlush(Payment.failed(1000L, 7L, new BigDecimal("100"), "CARD", "x")))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_payments_enrollment_id");
    }

    @Test
    void secondCertificateForTheSameEnrollmentViolatesTheUniqueKey() {
        certificates.saveAndFlush(Certificate.issue(1001L, 7L, 2L, Instant.parse("2026-12-11T10:00:00Z")));

        assertThatThrownBy(() -> certificates.saveAndFlush(
                Certificate.issue(1001L, 7L, 2L, Instant.parse("2027-01-01T10:00:00Z"))))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_certificates_enrollment_id");
    }

    @Test
    void filterByStatus() {
        payments.saveAndFlush(Payment.failed(1002L, 7L, BigDecimal.TEN, "DECLINED_CARD", "Card declined"));

        assertThat(payments.findByStatus(PaymentStatus.FAILED, PageRequest.of(0, 10)).getContent())
                .extracting(Payment::getEnrollmentId).containsExactly(1002L);
    }

    @Test
    void seedPaymentsHaveTheirHistory() {
        Payment seeded = payments.findByEnrollmentId(3L).orElseThrow();

        Payment withHistory = payments.findWithHistoryById(seeded.getId()).orElseThrow();

        assertThat(withHistory.getHistory()).extracting(PaymentStatusHistory::getStatus)
                .containsExactly(PaymentStatus.PENDING, PaymentStatus.SUCCEEDED);
    }

    @Test
    void historyIsSavedTogetherWithThePayment() {
        Payment saved = payments.saveAndFlush(Payment.failed(1003L, 7L, BigDecimal.TEN, "DECLINED_CARD", "Card declined"));

        Payment loaded = payments.findWithHistoryById(saved.getId()).orElseThrow();

        assertThat(loaded.getHistory()).extracting(PaymentStatusHistory::getStatus, PaymentStatusHistory::getReason)
                .containsExactly(tuple(PaymentStatus.PENDING, null), tuple(PaymentStatus.FAILED, "Card declined"));
    }
}
