package kz.onlinecourses.common.error;

import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;

final class Problems {

    static final String TIMESTAMP = "timestamp";

    private Problems() {
    }

    static ProblemDetail create(HttpStatus status, URI type, String title, String detail,
                                HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(type);
        problem.setTitle(title);
        return complete(problem, request.getRequestURI());
    }

    static ProblemDetail complete(ProblemDetail problem, String path) {
        if (problem.getInstance() == null && path != null) {
            problem.setInstance(URI.create(path));
        }
        if (problem.getProperties() == null || !problem.getProperties().containsKey(TIMESTAMP)) {
            problem.setProperty(TIMESTAMP, Instant.now());
        }
        return problem;
    }
}
