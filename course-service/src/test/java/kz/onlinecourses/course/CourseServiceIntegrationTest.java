package kz.onlinecourses.course;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import kz.onlinecourses.common.events.EnrollmentCreated;
import kz.onlinecourses.common.events.SeatReserved;
import kz.onlinecourses.common.events.Topics;
import kz.onlinecourses.course.application.CourseSearchCriteria;
import kz.onlinecourses.course.application.CourseService;
import kz.onlinecourses.course.domain.Course;
import kz.onlinecourses.course.domain.CourseStatus;
import kz.onlinecourses.course.domain.SeatReservationStatus;
import kz.onlinecourses.course.persistence.CourseRepository;
import kz.onlinecourses.course.persistence.SeatReservationRepository;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.serializer.JsonDeserializer;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class CourseServiceIntegrationTest {

    private static final Long JAVA_FUNDAMENTALS_ID = 1L;
    private static final Long SEED_TEACHER_ID = 2L;
    private static final String SEED_DRAFT_TITLE = "Kafka in Practice";

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Container
    @ServiceConnection
    static KafkaContainer kafka = new KafkaContainer("apache/kafka:3.9.1");

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private KafkaTemplate<String, Object> kafkaTemplate;

    @Autowired
    private CourseRepository courses;

    @Autowired
    private SeatReservationRepository reservations;

    @Autowired
    private CourseService courseService;

    @Autowired
    private MockMvc mvc;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private static void loggedInAs(Long id, String role) {
        Jwt jwt = Jwt.withTokenValue("token").header("alg", "HS256").subject(String.valueOf(id)).build();
        SecurityContextHolder.getContext().setAuthentication(
                new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_" + role))));
    }

    private List<String> titles(CourseStatus status) {
        return courseService.search(new CourseSearchCriteria(null, null, status), PageRequest.of(0, 100))
                .map(Course::getTitle)
                .getContent();
    }

    @Test
    void studentNeverSeesDrafts() {
        loggedInAs(1L, "STUDENT");

        assertThat(titles(CourseStatus.DRAFT)).isEmpty();
        assertThat(titles(null)).hasSize(3).doesNotContain(SEED_DRAFT_TITLE);
    }

    @Test
    void teacherSeesOnlyOwnDrafts() {
        loggedInAs(SEED_TEACHER_ID, "TEACHER");
        assertThat(titles(CourseStatus.DRAFT)).containsExactly(SEED_DRAFT_TITLE);

        loggedInAs(5L, "TEACHER");
        assertThat(titles(CourseStatus.DRAFT)).isEmpty();
    }

    private Long seedDraftId() {
        return jdbc.queryForObject("SELECT id FROM courses WHERE title = ?", Long.class, SEED_DRAFT_TITLE);
    }

    private static JwtRequestPostProcessor token(Long id, String role) {
        return jwt().jwt(j -> j.subject(String.valueOf(id)))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    @Test
    void draftByIdIsNotFoundForStudentAndOtherTeacher() throws Exception {
        Long draftId = seedDraftId();

        mvc.perform(get("/api/v1/courses/{id}", draftId).with(token(1L, "STUDENT")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
        mvc.perform(get("/api/v1/courses/{id}", draftId).with(token(5L, "TEACHER")))
                .andExpect(status().isNotFound());
    }

    @Test
    void draftByIdIsVisibleToAuthorAndAdmin() throws Exception {
        Long draftId = seedDraftId();

        mvc.perform(get("/api/v1/courses/{id}", draftId).with(token(SEED_TEACHER_ID, "TEACHER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value(SEED_DRAFT_TITLE))
                .andExpect(jsonPath("$.status").value("DRAFT"));
        mvc.perform(get("/api/v1/courses/{id}", draftId).with(token(3L, "ADMIN")))
                .andExpect(status().isOk());
    }

    @Test
    void publishedCourseByIdIsVisibleToStudent() throws Exception {
        mvc.perform(get("/api/v1/courses/{id}", JAVA_FUNDAMENTALS_ID).with(token(1L, "STUDENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lessons.length()").value(3));
    }

    @Test
    void adminSeesAllDrafts() {
        loggedInAs(3L, "ADMIN");

        assertThat(titles(CourseStatus.DRAFT)).containsExactly(SEED_DRAFT_TITLE);
    }

    @Test
    void flywayAppliesAllMigrationsWithSeed() {
        List<String> versions = jdbc.queryForList(
                "SELECT version FROM flyway_schema_history WHERE success ORDER BY installed_rank", String.class);
        Integer published = jdbc.queryForObject(
                "SELECT count(*) FROM courses WHERE status = 'PUBLISHED'", Integer.class);
        Integer reservationTable = jdbc.queryForObject(
                "SELECT count(*) FROM information_schema.tables WHERE table_name = 'seat_reservation'", Integer.class);

        assertThat(versions).containsExactly("1", "2", "3");
        assertThat(published).isEqualTo(3);
        assertThat(reservationTable).isEqualTo(1);
    }

    @Test
    void enrollmentCreatedReservesSeatAndPublishesSeatReserved() {
        Long enrollmentId = 9001L;
        int seatsBefore = courses.findById(JAVA_FUNDAMENTALS_ID).orElseThrow().getReservedSeats();

        try (Consumer<String, Object> consumer = courseEventsConsumer()) {
            kafkaTemplate.send(Topics.ENROLLMENT_EVENTS, String.valueOf(enrollmentId), new EnrollmentCreated(
                    UUID.randomUUID(), Instant.now(), enrollmentId, 1L, JAVA_FUNDAMENTALS_ID, new BigDecimal("25000")));

            ConsumerRecord<String, Object> record =
                    KafkaTestUtils.getSingleRecord(consumer, Topics.COURSE_EVENTS, Duration.ofSeconds(30));

            assertThat(record.key()).isEqualTo(String.valueOf(enrollmentId));
            assertThat(record.value()).isInstanceOfSatisfying(SeatReserved.class, event -> {
                assertThat(event.enrollmentId()).isEqualTo(enrollmentId);
                assertThat(event.courseId()).isEqualTo(JAVA_FUNDAMENTALS_ID);
            });
        }

        assertThat(reservations.findById(enrollmentId).orElseThrow().getStatus())
                .isEqualTo(SeatReservationStatus.RESERVED);
        assertThat(courses.findById(JAVA_FUNDAMENTALS_ID).orElseThrow().getReservedSeats())
                .isEqualTo(seatsBefore + 1);
    }

    private Consumer<String, Object> courseEventsConsumer() {
        Map<String, Object> props = KafkaTestUtils.consumerProps(
                kafka.getBootstrapServers(), "test-" + UUID.randomUUID(), "false");
        props.put(JsonDeserializer.TRUSTED_PACKAGES, "kz.onlinecourses.common.events");
        Consumer<String, Object> consumer = new DefaultKafkaConsumerFactory<String, Object>(
                props, new StringDeserializer(), new JsonDeserializer<>()).createConsumer();
        consumer.subscribe(List.of(Topics.COURSE_EVENTS));
        return consumer;
    }
}
