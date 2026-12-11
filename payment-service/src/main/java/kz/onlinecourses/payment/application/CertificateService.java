package kz.onlinecourses.payment.application;

import java.time.Instant;
import kz.onlinecourses.common.error.ForbiddenOperationException;
import kz.onlinecourses.common.error.NotFoundException;
import kz.onlinecourses.common.events.EnrollmentCompleted;
import kz.onlinecourses.common.security.CurrentUser;
import kz.onlinecourses.payment.domain.Certificate;
import kz.onlinecourses.payment.persistence.CertificateRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CertificateService {

    private static final Logger log = LoggerFactory.getLogger(CertificateService.class);

    private final CertificateRepository certificates;
    private final CurrentUser currentUser;
    private final PaymentMetrics metrics;

    public CertificateService(CertificateRepository certificates, CurrentUser currentUser, PaymentMetrics metrics) {
        this.certificates = certificates;
        this.currentUser = currentUser;
        this.metrics = metrics;
    }

    @Transactional
    public boolean issue(EnrollmentCompleted event) {
        if (certificates.existsByEnrollmentId(event.enrollmentId())) {
            log.info("Certificate for enrollment {} already exists, ignoring the repeated EnrollmentCompleted",
                    event.enrollmentId());
            return false;
        }
        Certificate certificate = certificates.save(Certificate.issue(
                event.enrollmentId(), event.studentId(), event.courseId(),
                event.occurredAt() != null ? event.occurredAt() : Instant.now()));
        log.info("Certificate {} issued to student {} for course {} (enrollment {})", certificate.getNumber(),
                certificate.getStudentId(), certificate.getCourseId(), certificate.getEnrollmentId());
        metrics.certificateIssued();
        return true;
    }

    @Transactional(readOnly = true)
    public Certificate get(Long certificateId) {
        Certificate certificate = certificates.findById(certificateId)
                .orElseThrow(() -> NotFoundException.of("Certificate", certificateId));
        if (!currentUser.isOwnerOrAdmin(certificate.getStudentId())) {
            throw new ForbiddenOperationException("Only the owner of the certificate or an admin can see it");
        }
        return certificate;
    }

    @Transactional(readOnly = true)
    public Page<Certificate> findMy(Long studentId, Pageable pageable) {
        return certificates.findByStudentId(studentId, pageable);
    }

    @Transactional(readOnly = true)
    public Certificate verify(String number) {
        return certificates.findByNumber(number)
                .orElseThrow(() -> new NotFoundException("Certificate " + number + " not found"));
    }
}
