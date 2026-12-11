package kz.onlinecourses.gateway.error;

import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.time.Instant;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.ResourceAccessException;

@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class DownstreamUnavailableExceptionHandler {

    static final String TITLE = "Service unavailable";
    static final String DETAIL = "Downstream service is unavailable";

    @ExceptionHandler(ResourceAccessException.class)
    public ProblemDetail handleDownstreamUnavailable(ResourceAccessException ex, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, DETAIL);
        problem.setTitle(TITLE);
        problem.setInstance(URI.create(request.getRequestURI()));
        problem.setProperty("timestamp", Instant.now());
        return problem;
    }
}
