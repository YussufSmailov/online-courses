package kz.onlinecourses.enrollment.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import kz.onlinecourses.common.events.EnrollmentCreated;
import kz.onlinecourses.common.events.SeatReserved;
import kz.onlinecourses.common.events.Topics;
import kz.onlinecourses.enrollment.application.CourseCatalog;
import kz.onlinecourses.enrollment.application.CourseSnapshot;
import kz.onlinecourses.enrollment.application.EnrollmentService;
import kz.onlinecourses.enrollment.domain.Enrollment;
import kz.onlinecourses.enrollment.domain.EnrollmentStatus;
import kz.onlinecourses.enrollment.domain.Money;
import kz.onlinecourses.enrollment.persistence.EnrollmentRepository;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.serializer.JsonDeserializer;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;

@SpringBootTest(properties = "security.jwt.secret=test-secret-for-integration-tests-only-0123456789")
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class EnrollmentKafkaIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Container
    @ServiceConnection
    static KafkaContainer kafka = new KafkaContainer("apache/kafka:3.9.1");

    private static final Long STUDENT_ID = 500L;
    private static final Long COURSE_ID = 2L;

    @MockitoBean
    private CourseCatalog courseCatalog;

    @Autowired
    private EnrollmentService enrollmentService;

    @Autowired
    private EnrollmentRepository enrollments;

    @Autowired
    private KafkaTemplate<String, Object> kafkaTemplate;

    @Test
    void creatingEnrollmentPublishesEnrollmentCreatedWithEnrollmentIdAsKey() {
        when(courseCatalog.getCourse(COURSE_ID))
                .thenReturn(new CourseSnapshot(COURSE_ID, "Spring Boot Workshop", "PUBLISHED", Money.of("60000", "KZT")));

        try (Consumer<String, Object> consumer = enrollmentEventsConsumer()) {
            Enrollment enrollment = enrollmentService.enroll(STUDENT_ID, COURSE_ID, null);

            ConsumerRecord<String, Object> record =
                    KafkaTestUtils.getSingleRecord(consumer, Topics.ENROLLMENT_EVENTS, Duration.ofSeconds(15));

            assertThat(record.key()).isEqualTo(String.valueOf(enrollment.getId()));
            assertThat(record.value()).isInstanceOfSatisfying(EnrollmentCreated.class, event -> {
                assertThat(event.enrollmentId()).isEqualTo(enrollment.getId());
                assertThat(event.studentId()).isEqualTo(STUDENT_ID);
                assertThat(event.courseId()).isEqualTo(COURSE_ID);
                assertThat(event.price()).isEqualByComparingTo("60000");
            });
        }
    }

    @Test
    void seatReservedFromCourseServiceMakesEnrollmentActive() {
        when(courseCatalog.getCourse(3L))
                .thenReturn(new CourseSnapshot(3L, "SQL for Analysts", "PUBLISHED", Money.of("18000", "KZT")));
        Enrollment enrollment = enrollmentService.enroll(STUDENT_ID, 3L, null);

        kafkaTemplate.send(Topics.COURSE_EVENTS, String.valueOf(enrollment.getId()),
                new SeatReserved(UUID.randomUUID(), Instant.now(), enrollment.getId(), 3L));

        await().atMost(Duration.ofSeconds(15)).untilAsserted(() ->
                assertThat(enrollments.findById(enrollment.getId()).orElseThrow().getStatus())
                        .isEqualTo(EnrollmentStatus.ACTIVE));
    }

    private Consumer<String, Object> enrollmentEventsConsumer() {
        Map<String, Object> props = KafkaTestUtils.consumerProps(kafka.getBootstrapServers(), "test-" + UUID.randomUUID(), "false");
        props.put(JsonDeserializer.TRUSTED_PACKAGES, "kz.onlinecourses.common.events");
        Consumer<String, Object> consumer = new DefaultKafkaConsumerFactory<String, Object>(
                props, new StringDeserializer(), new JsonDeserializer<>()).createConsumer();
        consumer.subscribe(List.of(Topics.ENROLLMENT_EVENTS));
        return consumer;
    }
}
