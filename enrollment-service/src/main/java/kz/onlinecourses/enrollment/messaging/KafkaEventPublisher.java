package kz.onlinecourses.enrollment.messaging;

import kz.onlinecourses.common.events.Topics;
import kz.onlinecourses.enrollment.application.IntegrationEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
class KafkaEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(KafkaEventPublisher.class);

    private final KafkaTemplate<String, Object> kafkaTemplate;

    KafkaEventPublisher(KafkaTemplate<String, Object> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void publish(IntegrationEvent event) {
        String key = String.valueOf(event.enrollmentId());
        String type = event.payload().getClass().getSimpleName();
        kafkaTemplate.send(Topics.ENROLLMENT_EVENTS, key, event.payload())
                .whenComplete((result, error) -> {
                    if (error != null) {
                        log.error("Failed to send {} for enrollment {}", type, key, error);
                    } else {
                        log.info("Sent {} for enrollment {} to {}-{}@{}", type, key,
                                result.getRecordMetadata().topic(), result.getRecordMetadata().partition(),
                                result.getRecordMetadata().offset());
                    }
                });
    }
}
