package kz.onlinecourses.payment.persistence;

import java.util.Optional;
import kz.onlinecourses.payment.domain.Payment;
import kz.onlinecourses.payment.domain.PaymentStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    Optional<Payment> findByEnrollmentId(Long enrollmentId);

    @EntityGraph(attributePaths = "history")
    Optional<Payment> findWithHistoryById(Long id);

    Page<Payment> findByStudentId(Long studentId, Pageable pageable);

    Page<Payment> findByStatus(PaymentStatus status, Pageable pageable);
}
