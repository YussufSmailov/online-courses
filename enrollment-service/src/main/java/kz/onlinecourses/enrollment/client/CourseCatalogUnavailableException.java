package kz.onlinecourses.enrollment.client;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

public class CourseCatalogUnavailableException extends ErrorResponseException {

    public static final String DETAIL = "Course catalog unavailable";

    public CourseCatalogUnavailableException(Throwable cause) {
        super(HttpStatus.SERVICE_UNAVAILABLE, problem(), cause);
    }

    private static ProblemDetail problem() {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, DETAIL);
        problem.setTitle("Service unavailable");
        return problem;
    }
}
