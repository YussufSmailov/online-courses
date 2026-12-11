package kz.onlinecourses.course.messaging;

import java.time.Instant;
import java.util.UUID;
import kz.onlinecourses.common.events.SeatRejected;
import kz.onlinecourses.common.events.SeatReserved;
import kz.onlinecourses.common.events.Topics;
import kz.onlinecourses.course.application.SeatOutcome;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
class CourseEventsPublisher {

    private static final Logger log = LoggerFactory.getLogger(CourseEventsPublisher.class);

    private final KafkaTemplate<String, Object> kafkaTemplate;

    CourseEventsPublisher(KafkaTemplate<String, Object> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    void publish(SeatOutcome outcome) {
        Object event = toEvent(outcome);
        String key = String.valueOf(outcome.enrollmentId());
        kafkaTemplate.send(Topics.COURSE_EVENTS, key, event).join();
        log.info("Sent {} for enrollment {}", event.getClass().getSimpleName(), key);
    }

    private Object toEvent(SeatOutcome outcome) {
        Instant now = Instant.now();
        if (outcome.reserved()) {
            return new SeatReserved(UUID.randomUUID(), now, outcome.enrollmentId(), outcome.courseId());
        }
        return new SeatRejected(UUID.randomUUID(), now, outcome.enrollmentId(), outcome.courseId(),
                outcome.rejectionReason().name());
    }
}
