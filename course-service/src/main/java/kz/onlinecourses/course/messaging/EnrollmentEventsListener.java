package kz.onlinecourses.course.messaging;

import java.util.function.Supplier;
import kz.onlinecourses.common.events.EnrollmentCancelled;
import kz.onlinecourses.common.events.EnrollmentCreated;
import kz.onlinecourses.common.events.Topics;
import kz.onlinecourses.course.application.SeatReservationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.kafka.annotation.KafkaHandler;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@KafkaListener(topics = Topics.ENROLLMENT_EVENTS)
class EnrollmentEventsListener {

    static final int MAX_ATTEMPTS = 3;

    private static final Logger log = LoggerFactory.getLogger(EnrollmentEventsListener.class);

    private final SeatReservationService seats;
    private final CourseEventsPublisher publisher;

    EnrollmentEventsListener(SeatReservationService seats, CourseEventsPublisher publisher) {
        this.seats = seats;
        this.publisher = publisher;
    }

    @KafkaHandler
    void on(EnrollmentCreated event) {
        log.info("EnrollmentCreated for enrollment {}, course {}", event.enrollmentId(), event.courseId());
        retryOnConflict(() -> seats.reserve(event.enrollmentId(), event.courseId()))
                .ifPresent(publisher::publish);
    }

    @KafkaHandler
    void on(EnrollmentCancelled event) {
        boolean released = retryOnConflict(() -> seats.release(event.enrollmentId()));
        if (released) {
            log.info("EnrollmentCancelled for enrollment {}: seat released", event.enrollmentId());
        } else {
            log.info("EnrollmentCancelled for enrollment {}: no reserved seat, ignored", event.enrollmentId());
        }
    }

    @KafkaHandler(isDefault = true)
    void onOther(Object event) {
        log.debug("Ignoring {} on {}", event.getClass().getSimpleName(), Topics.ENROLLMENT_EVENTS);
    }

    private static <T> T retryOnConflict(Supplier<T> action) {
        for (int attempt = 1; ; attempt++) {
            try {
                return action.get();
            } catch (OptimisticLockingFailureException e) {
                if (attempt >= MAX_ATTEMPTS) {
                    throw e;
                }
                log.warn("Concurrent change of a course, attempt {} of {}", attempt, MAX_ATTEMPTS);
            }
        }
    }
}
