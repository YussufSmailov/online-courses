package kz.onlinecourses.payment.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import kz.onlinecourses.common.error.ForbiddenOperationException;
import kz.onlinecourses.common.error.NotFoundException;
import kz.onlinecourses.common.events.EnrollmentCompleted;
import kz.onlinecourses.common.security.CurrentUser;
import kz.onlinecourses.payment.domain.Certificate;
import kz.onlinecourses.payment.persistence.CertificateRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CertificateServiceTest {

    @Mock
    private CertificateRepository certificates;

    @Mock
    private CurrentUser currentUser;

    private SimpleMeterRegistry registry;
    private CertificateService service;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        service = new CertificateService(certificates, currentUser, new PaymentMetrics(registry));
    }

    private static EnrollmentCompleted completed(Long enrollmentId) {
        return new EnrollmentCompleted(UUID.randomUUID(), Instant.parse("2026-12-11T10:00:00Z"), enrollmentId, 1L, 3L);
    }

    @Test
    void completedEnrollmentGetsACertificate() {
        when(certificates.existsByEnrollmentId(50L)).thenReturn(false);
        when(certificates.save(any(Certificate.class))).thenAnswer(invocation -> invocation.getArgument(0));

        assertThat(service.issue(completed(50L))).isTrue();

        ArgumentCaptor<Certificate> saved = ArgumentCaptor.forClass(Certificate.class);
        verify(certificates).save(saved.capture());
        assertThat(saved.getValue().getNumber()).isEqualTo("OC-2026-000050");
        assertThat(saved.getValue().getCourseId()).isEqualTo(3L);
        assertThat(registry.get("certificates.issued").counter().count()).isEqualTo(1.0);
    }

    @Test
    void repeatedEventIssuesNothing() {
        when(certificates.existsByEnrollmentId(50L)).thenReturn(true);

        assertThat(service.issue(completed(50L))).isFalse();

        verify(certificates, never()).save(any());
        assertThat(registry.get("certificates.issued").counter().count()).isZero();
    }

    @Test
    void otherStudentCannotSeeTheCertificate() {
        when(certificates.findById(1L)).thenReturn(Optional.of(Certificate.issue(50L, 1L, 3L, Instant.now())));
        when(currentUser.isOwnerOrAdmin(1L)).thenReturn(false);

        assertThatThrownBy(() -> service.get(1L)).isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void unknownNumberIs404() {
        when(certificates.findByNumber("OC-2026-999999")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.verify("OC-2026-999999")).isInstanceOf(NotFoundException.class);
    }
}
