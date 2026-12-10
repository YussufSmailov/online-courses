package kz.onlinecourses.enrollment.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import kz.onlinecourses.common.error.NotFoundException;
import kz.onlinecourses.enrollment.application.CourseSnapshot;
import kz.onlinecourses.enrollment.domain.Money;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/**
 * The HTTP client without a real course-service: MockRestServiceServer (from spring-test) answers
 * instead of the network. Checks that we read course-service's real JSON shape correctly.
 */
class RestCourseCatalogTest {

    private static final String BASE_URL = "http://course-service:8082";

    private MockRestServiceServer server;
    private RestCourseCatalog catalog;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl(BASE_URL);
        server = MockRestServiceServer.bindTo(builder).build();
        catalog = new RestCourseCatalog(builder.build());
    }

    @Test
    void readsCourseResponseOfCourseService() {
        // The same shape as course-service's CourseResponse; extra fields are ignored.
        String json = """
                {
                  "id": 1,
                  "title": "Java Fundamentals",
                  "description": "Syntax, OOP, collections and streams from zero.",
                  "category": "programming",
                  "teacherId": 2,
                  "price": {"amount": 25000.00, "currency": "KZT"},
                  "capacity": 30,
                  "reservedSeats": 0,
                  "availableSeats": 30,
                  "status": "PUBLISHED",
                  "lessons": [{"id": 1, "title": "Variables and types", "position": 1, "durationMinutes": 45}]
                }
                """;
        server.expect(requestTo(BASE_URL + "/api/v1/courses/1"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));

        CourseSnapshot course = catalog.getCourse(1L);

        assertThat(course).isEqualTo(new CourseSnapshot(1L, "Java Fundamentals", "PUBLISHED", Money.of("25000", "KZT")));
        assertThat(course.isPublished()).isTrue();
        server.verify();
    }

    @Test
    void notFoundFromCourseServiceBecomesNotFoundException() {
        server.expect(requestTo(BASE_URL + "/api/v1/courses/99"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND)
                        .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                        .body("{\"status\":404,\"detail\":\"Course 99 not found\"}"));

        assertThatThrownBy(() -> catalog.getCourse(99L))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("Course 99 not found");
    }
}
