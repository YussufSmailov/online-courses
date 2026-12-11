package kz.onlinecourses.gateway.error;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.http.ProblemDetail;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.client.ResourceAccessException;

class DownstreamUnavailableExceptionHandlerTest {

    private final DownstreamUnavailableExceptionHandler handler = new DownstreamUnavailableExceptionHandler();

    @Test
    void connectionErrorBecomes503ProblemDetail() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/courses/1");

        ProblemDetail problem = handler.handleDownstreamUnavailable(
                new ResourceAccessException("I/O error: Connection refused"), request);

        assertThat(problem.getStatus()).isEqualTo(503);
        assertThat(problem.getTitle()).isEqualTo("Service unavailable");
        assertThat(problem.getDetail()).isEqualTo("Downstream service is unavailable");
        assertThat(problem.getInstance()).isEqualTo(URI.create("/api/v1/courses/1"));
        assertThat(problem.getProperties()).containsKey("timestamp");
        assertThat(problem.getProperties().get("timestamp")).isInstanceOf(Instant.class);
    }
}
