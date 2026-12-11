package kz.onlinecourses.payment.persistence;

import java.util.Optional;
import kz.onlinecourses.payment.domain.Certificate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CertificateRepository extends JpaRepository<Certificate, Long> {

    boolean existsByEnrollmentId(Long enrollmentId);

    Page<Certificate> findByStudentId(Long studentId, Pageable pageable);

    Optional<Certificate> findByNumber(String number);
}
