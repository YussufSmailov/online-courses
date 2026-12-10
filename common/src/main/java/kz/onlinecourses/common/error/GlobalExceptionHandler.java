package kz.onlinecourses.common.error;

import jakarta.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.List;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Turns exceptions into RFC 9457 ProblemDetail responses for every servlet service.
 *
 * <p>Extends {@link ResponseEntityExceptionHandler}: Spring already maps its own MVC
 * exceptions (bad JSON -> 400, unknown URL -> 404, wrong method -> 405, ...) to
 * ProblemDetail; we only add our fields and our exceptions.
 *
 * <p>Registered by {@link ErrorHandlingAutoConfiguration}, not by component scan.
 * Lowest precedence: the handlers for data-access and security exceptions, and any
 * service-specific advice with an {@code @Order}, are asked first.
 */
@RestControllerAdvice
@Order(Ordered.LOWEST_PRECEDENCE)
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    // ---- our exceptions -------------------------------------------------------------

    @ExceptionHandler(NotFoundException.class)
    public ProblemDetail handleNotFound(NotFoundException ex, HttpServletRequest request) {
        return Problems.create(HttpStatus.NOT_FOUND, ProblemTypes.NOT_FOUND,
                "Resource not found", ex.getMessage(), request);
    }

    @ExceptionHandler(ConflictException.class)
    public ProblemDetail handleConflict(ConflictException ex, HttpServletRequest request) {
        return Problems.create(HttpStatus.CONFLICT, ProblemTypes.CONFLICT,
                "Conflict", ex.getMessage(), request);
    }

    @ExceptionHandler(BusinessRuleException.class)
    public ProblemDetail handleBusinessRule(BusinessRuleException ex, HttpServletRequest request) {
        return Problems.create(HttpStatus.CONFLICT, ProblemTypes.BUSINESS_RULE,
                "Business rule violated", ex.getMessage(), request);
    }

    @ExceptionHandler(ForbiddenOperationException.class)
    public ProblemDetail handleForbidden(ForbiddenOperationException ex, HttpServletRequest request) {
        return Problems.create(HttpStatus.FORBIDDEN, ProblemTypes.FORBIDDEN,
                "Forbidden", ex.getMessage(), request);
    }

    /** Anything not handled elsewhere: log the stack trace, send the client nothing internal. */
    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception ex, HttpServletRequest request) {
        logger.error("Unhandled exception on " + request.getMethod() + " " + request.getRequestURI(), ex);
        return Problems.create(HttpStatus.INTERNAL_SERVER_ERROR, ProblemTypes.INTERNAL,
                "Internal server error", "Unexpected error. Please try again later.", request);
    }

    // ---- validation (400 with the list of invalid fields) -------------------------------

    /** {@code @Valid @RequestBody} failed. */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<FieldViolation> violations = new ArrayList<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            violations.add(new FieldViolation(error.getField(), error.getDefaultMessage()));
        }
        ex.getBindingResult().getGlobalErrors().forEach(error ->
                violations.add(new FieldViolation(error.getObjectName(), error.getDefaultMessage())));
        return handleExceptionInternal(ex, validationProblem(violations), headers, status, request);
    }

    /**
     * Constraints directly on controller parameters failed, e.g. {@code @PathVariable @Positive Long id}.
     *
     * <p>When a controller method has such a constraint, Spring validates the whole method, and
     * a failed {@code @Valid @RequestBody} arrives here too (not in handleMethodArgumentNotValid).
     * Its errors are FieldErrors: report the field ("title", "price.amount"), not the parameter name.
     */
    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(
            HandlerMethodValidationException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<FieldViolation> violations = new ArrayList<>();
        ex.getParameterValidationResults().forEach(result -> {
            String parameter = result.getMethodParameter().getParameterName();
            for (MessageSourceResolvable error : result.getResolvableErrors()) {
                String field = error instanceof FieldError fieldError ? fieldError.getField() : parameter;
                violations.add(new FieldViolation(field, error.getDefaultMessage()));
            }
        });
        return handleExceptionInternal(ex, validationProblem(violations), headers, status, request);
    }

    private static ProblemDetail validationProblem(List<FieldViolation> violations) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
                "Request has " + violations.size() + " invalid field(s)");
        problem.setType(ProblemTypes.VALIDATION);
        problem.setTitle("Validation failed");
        problem.setProperty("errors", violations);
        return problem;
    }

    // ---- common fields for every response built by ResponseEntityExceptionHandler ----------

    /** Every Spring-built ProblemDetail passes through here: add instance and timestamp. */
    @Override
    protected ResponseEntity<Object> createResponseEntity(
            Object body, HttpHeaders headers, HttpStatusCode statusCode, WebRequest request) {
        if (body instanceof ProblemDetail problem && request instanceof ServletWebRequest servletRequest) {
            Problems.complete(problem, servletRequest.getRequest().getRequestURI());
        }
        return super.createResponseEntity(body, headers, statusCode, request);
    }
}
