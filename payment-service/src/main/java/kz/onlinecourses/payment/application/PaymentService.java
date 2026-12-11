package kz.onlinecourses.payment.application;

import java.util.List;
import java.util.Optional;
import kz.onlinecourses.common.error.ForbiddenOperationException;
import kz.onlinecourses.common.error.NotFoundException;
import kz.onlinecourses.common.events.PaymentRequested;
import kz.onlinecourses.common.security.CurrentUser;
import kz.onlinecourses.payment.domain.Payment;
import kz.onlinecourses.payment.domain.PaymentDecision;
import kz.onlinecourses.payment.domain.PaymentSimulator;
import kz.onlinecourses.payment.domain.PaymentStatus;
import kz.onlinecourses.payment.domain.PaymentStatusHistory;
import kz.onlinecourses.payment.persistence.PaymentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final PaymentRepository payments;
    private final PaymentSimulator simulator;
    private final CurrentUser currentUser;
    private final ApplicationEventPublisher events;
    private final PaymentMetrics metrics;

    public PaymentService(PaymentRepository payments, PaymentSimulator simulator, CurrentUser currentUser,
                          ApplicationEventPublisher events, PaymentMetrics metrics) {
        this.payments = payments;
        this.simulator = simulator;
        this.currentUser = currentUser;
        this.events = events;
        this.metrics = metrics;
    }

    @Transactional
    public Payment process(PaymentRequested request) {
        if (request.enrollmentId() == null || request.studentId() == null || request.amount() == null) {
            throw new IllegalArgumentException("PaymentRequested without enrollmentId, studentId or amount: " + request);
        }
        Optional<Payment> existing = payments.findByEnrollmentId(request.enrollmentId());
        if (existing.isPresent()) {
            Payment payment = existing.get();
            log.info("Repeated PaymentRequested for enrollment {}: payment {} is already {}, sending the result again",
                    request.enrollmentId(), payment.getId(), payment.getStatus());
            events.publishEvent(PaymentEvents.result(payment));
            return payment;
        }

        PaymentDecision decision = simulator.decide(request.amount(), request.paymentMethod());
        Payment payment = decision.approved()
                ? Payment.succeeded(request.enrollmentId(), request.studentId(), request.amount(), request.paymentMethod())
                : Payment.failed(request.enrollmentId(), request.studentId(), request.amount(), request.paymentMethod(),
                        decision.reason());
        payments.save(payment);

        log.info("Payment {} for enrollment {}: {} {} {} by {}{}", payment.getId(), payment.getEnrollmentId(),
                payment.getStatus(), payment.getAmount().toPlainString(), payment.getCurrency(), payment.getMethod(),
                payment.isSucceeded() ? "" : " (" + payment.getFailureReason() + ")");
        events.publishEvent(PaymentEvents.result(payment));
        metrics.paymentProcessed(payment);
        return payment;
    }

    @Transactional(readOnly = true)
    public Payment get(Long paymentId) {
        Payment payment = payments.findById(paymentId)
                .orElseThrow(() -> NotFoundException.of("Payment", paymentId));
        requireOwnerOrAdmin(payment.getStudentId(), "Only the student who paid or an admin can see this payment");
        return payment;
    }

    @Transactional(readOnly = true)
    public Payment getByEnrollment(Long enrollmentId) {
        Payment payment = payments.findByEnrollmentId(enrollmentId)
                .orElseThrow(() -> new NotFoundException("No payment for enrollment " + enrollmentId));
        requireOwnerOrAdmin(payment.getStudentId(), "Only the student who paid or an admin can see this payment");
        return payment;
    }

    @Transactional(readOnly = true)
    public List<PaymentStatusHistory> history(Long paymentId) {
        Payment payment = payments.findWithHistoryById(paymentId)
                .orElseThrow(() -> NotFoundException.of("Payment", paymentId));
        requireOwnerOrAdmin(payment.getStudentId(), "Only the student who paid or an admin can see this payment");
        return payment.getHistory();
    }

    @Transactional(readOnly = true)
    public Page<Payment> findMy(Long studentId, Pageable pageable) {
        return payments.findByStudentId(studentId, pageable);
    }

    @Transactional(readOnly = true)
    public Page<Payment> search(PaymentStatus status, Pageable pageable) {
        return status == null ? payments.findAll(pageable) : payments.findByStatus(status, pageable);
    }

    private void requireOwnerOrAdmin(Long ownerId, String message) {
        if (!currentUser.isOwnerOrAdmin(ownerId)) {
            throw new ForbiddenOperationException(message);
        }
    }
}
