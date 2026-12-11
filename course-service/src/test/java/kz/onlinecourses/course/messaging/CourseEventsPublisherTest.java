package kz.onlinecourses.course.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.concurrent.CompletableFuture;
import kz.onlinecourses.common.events.SeatRejected;
import kz.onlinecourses.common.events.SeatReserved;
import kz.onlinecourses.common.events.Topics;
import kz.onlinecourses.course.application.SeatOutcome;
import kz.onlinecourses.course.domain.SeatRejectionReason;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;

@ExtendWith(MockitoExtension.class)
class CourseEventsPublisherTest {

    @Mock
    private KafkaTemplate<String, Object> kafkaTemplate;

    private CourseEventsPublisher publisher;

    @BeforeEach
    void setUp() {
        publisher = new CourseEventsPublisher(kafkaTemplate);
        when(kafkaTemplate.send(anyString(), anyString(), any())).thenReturn(CompletableFuture.completedFuture(null));
    }

    private Object sentEvent() {
        ArgumentCaptor<Object> event = ArgumentCaptor.forClass(Object.class);
        verify(kafkaTemplate).send(eq(Topics.COURSE_EVENTS), eq("100"), event.capture());
        return event.getValue();
    }

    @Test
    void reservedOutcomeBecomesSeatReservedKeyedByEnrollmentId() {
        publisher.publish(SeatOutcome.reserved(100L, 7L));

        assertThat(sentEvent()).isInstanceOfSatisfying(SeatReserved.class, event -> {
            assertThat(event.enrollmentId()).isEqualTo(100L);
            assertThat(event.courseId()).isEqualTo(7L);
            assertThat(event.eventId()).isNotNull();
        });
    }

    @Test
    void rejectedOutcomeBecomesSeatRejectedWithReason() {
        publisher.publish(SeatOutcome.rejected(100L, 7L, SeatRejectionReason.COURSE_FULL));

        assertThat(sentEvent()).isInstanceOfSatisfying(SeatRejected.class,
                event -> assertThat(event.reason()).isEqualTo("COURSE_FULL"));
    }
}
