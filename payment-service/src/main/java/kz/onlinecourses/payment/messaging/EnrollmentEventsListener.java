package kz.onlinecourses.payment.messaging;

import kz.onlinecourses.common.events.EnrollmentCompleted;
import kz.onlinecourses.common.events.PaymentRequested;
import kz.onlinecourses.common.events.Topics;
import kz.onlinecourses.payment.application.CertificateService;
import kz.onlinecourses.payment.application.PaymentService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaHandler;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@KafkaListener(topics = Topics.ENROLLMENT_EVENTS)
class EnrollmentEventsListener {

    private static final Logger log = LoggerFactory.getLogger(EnrollmentEventsListener.class);

    private final PaymentService paymentService;
    private final CertificateService certificateService;

    EnrollmentEventsListener(PaymentService paymentService, CertificateService certificateService) {
        this.paymentService = paymentService;
        this.certificateService = certificateService;
    }

    @KafkaHandler
    void on(PaymentRequested event) {
        log.info("PaymentRequested for enrollment {}: {} by {}", event.enrollmentId(), event.amount(),
                event.paymentMethod());
        paymentService.process(event);
    }

    @KafkaHandler
    void on(EnrollmentCompleted event) {
        log.info("EnrollmentCompleted for enrollment {} (student {}, course {})", event.enrollmentId(),
                event.studentId(), event.courseId());
        certificateService.issue(event);
    }

    @KafkaHandler(isDefault = true)
    void onOther(Object event) {
        log.debug("Ignoring {} on {}", event.getClass().getSimpleName(), Topics.ENROLLMENT_EVENTS);
    }
}
