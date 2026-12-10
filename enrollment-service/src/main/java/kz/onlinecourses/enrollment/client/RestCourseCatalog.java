package kz.onlinecourses.enrollment.client;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import java.math.BigDecimal;
import kz.onlinecourses.common.error.NotFoundException;
import kz.onlinecourses.enrollment.application.CourseCatalog;
import kz.onlinecourses.enrollment.application.CourseSnapshot;
import kz.onlinecourses.enrollment.domain.Money;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * {@link CourseCatalog} over HTTP: {@code GET /api/v1/courses/{id}} on course-service.
 *
 * <p>The JSON is read into private records that mirror only the fields we need; Jackson
 * ignores the other fields (lessons, capacity, ...), so course-service may add fields
 * without breaking us. Then the JSON shape is turned into {@link CourseSnapshot} with a
 * domain {@link Money}: nothing outside this class knows how course-service writes JSON.
 *
 * <p>Errors:
 * <ul>
 * </ul>
 */
@Component
class RestCourseCatalog implements CourseCatalog {

    static final String CIRCUIT_BREAKER = "courseService";

    private static final Logger log = LoggerFactory.getLogger(RestCourseCatalog.class);

    private final RestClient restClient;

    RestCourseCatalog(@Qualifier(CourseClientConfig.COURSE_SERVICE_REST_CLIENT) RestClient restClient) {
        this.restClient = restClient;
    }

    @Override
    @CircuitBreaker(name = CIRCUIT_BREAKER, fallbackMethod = "catalogUnavailable")
    public CourseSnapshot getCourse(Long courseId) {
        CourseJson course = restClient.get()
                .uri("/api/v1/courses/{id}", courseId)
                .retrieve()
                .onStatus(status -> status.isSameCodeAs(HttpStatus.NOT_FOUND), (request, response) -> {
                    throw NotFoundException.of("Course", courseId);
                })
                .body(CourseJson.class);
        if (course == null || course.price() == null) {
            throw new IllegalStateException("course-service returned an empty course " + courseId);
        }
        return new CourseSnapshot(
                course.id(),
                course.title(),
                course.status(),
                new Money(course.price().amount(), course.price().currency()));
    }

    private CourseSnapshot catalogUnavailable(Long courseId, RestClientException cause) {
        log.warn("course-service call failed for course {}: {}", courseId, cause.toString());
        throw new CourseCatalogUnavailableException(cause);
    }

    private CourseSnapshot catalogUnavailable(Long courseId, CallNotPermittedException cause) {
        log.warn("Circuit breaker {} is open, course {} not checked", CIRCUIT_BREAKER, courseId);
        throw new CourseCatalogUnavailableException(cause);
    }

    /** The part of course-service's CourseResponse that we read. Field names must match its JSON. */
    private record CourseJson(Long id, String title, String status, PriceJson price) {
    }

    /** {"amount": 25000.00, "currency": "KZT"} */
    private record PriceJson(BigDecimal amount, String currency) {
    }
}
