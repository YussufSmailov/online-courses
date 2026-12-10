package kz.onlinecourses.enrollment.client;

import java.math.BigDecimal;
import kz.onlinecourses.common.error.NotFoundException;
import kz.onlinecourses.enrollment.application.CourseCatalog;
import kz.onlinecourses.enrollment.application.CourseSnapshot;
import kz.onlinecourses.enrollment.domain.Money;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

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
 *   <li>404 from course-service -> {@link NotFoundException} (our client gets 404 too);</li>
 *   <li>other 4xx/5xx, timeouts, connection refused -> Spring's RestClientException, for now a 500.
 *       Task #9 wraps this call in a circuit breaker with a 503 fallback.</li>
 * </ul>
 */
@Component
class RestCourseCatalog implements CourseCatalog {

    private final RestClient restClient;

    RestCourseCatalog(@Qualifier(CourseClientConfig.COURSE_SERVICE_REST_CLIENT) RestClient restClient) {
        this.restClient = restClient;
    }

    @Override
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

    /** The part of course-service's CourseResponse that we read. Field names must match its JSON. */
    private record CourseJson(Long id, String title, String status, PriceJson price) {
    }

    /** {"amount": 25000.00, "currency": "KZT"} */
    private record PriceJson(BigDecimal amount, String currency) {
    }
}
