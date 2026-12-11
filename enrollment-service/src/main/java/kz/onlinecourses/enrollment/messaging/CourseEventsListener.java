package kz.onlinecourses.enrollment.messaging;

import kz.onlinecourses.common.events.SeatRejected;
import kz.onlinecourses.common.events.SeatReserved;
import kz.onlinecourses.common.events.Topics;
import kz.onlinecourses.enrollment.application.EnrollmentSagaService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaHandler;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@KafkaListener(topics = Topics.COURSE_EVENTS)
class CourseEventsListener {

    private static final Logger log = LoggerFactory.getLogger(CourseEventsListener.class);

    private final EnrollmentSagaService saga;

    CourseEventsListener(EnrollmentSagaService saga) {
        this.saga = saga;
    }

    @KafkaHandler
    void on(SeatReserved event) {
        log.info("SeatReserved for enrollment {}", event.enrollmentId());
        saga.onSeatReserved(event.enrollmentId());
    }

    @KafkaHandler
    void on(SeatRejected event) {
        log.info("SeatRejected for enrollment {}: {}", event.enrollmentId(), event.reason());
        saga.onSeatRejected(event.enrollmentId(), event.reason());
    }

    @KafkaHandler(isDefault = true)
    void onOther(Object event) {
        log.debug("Ignoring {} on {}", event.getClass().getSimpleName(), Topics.COURSE_EVENTS);
    }
}
