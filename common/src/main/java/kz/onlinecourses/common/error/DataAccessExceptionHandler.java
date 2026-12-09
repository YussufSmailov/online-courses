package kz.onlinecourses.common.error;

import jakarta.servlet.http.HttpServletRequest;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Database errors that are the client's "fault" or a race, not a bug: both 409.
 * A separate class so it is registered only when spring-tx is on the classpath.
 * Asked before {@link GlobalExceptionHandler}, whose catch-all would otherwise make them 500.
 */
@RestControllerAdvice
@Order(Ordered.LOWEST_PRECEDENCE - 10)
public class DataAccessExceptionHandler {

    private static final Log log = LogFactory.getLog(DataAccessExceptionHandler.class);

    /**
     * Two requests changed the same row; {@code @Version} detected it. The JPA flavour,
     * ObjectOptimisticLockingFailureException, is a subclass, so it lands here too.
     */
    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ProblemDetail handleOptimisticLock(OptimisticLockingFailureException ex, HttpServletRequest request) {
        return Problems.create(HttpStatus.CONFLICT, ProblemTypes.CONCURRENT_UPDATE, "Concurrent update",
                "The resource was changed by another request. Reload it and try again.", request);
    }

    /** A DB constraint (unique, foreign key, not null) rejected the write. SQL details stay in the log. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleDataIntegrity(DataIntegrityViolationException ex, HttpServletRequest request) {
        log.warn("Data integrity violation on " + request.getRequestURI() + ": " + ex.getMostSpecificCause().getMessage());
        return Problems.create(HttpStatus.CONFLICT, ProblemTypes.DATA_INTEGRITY, "Data integrity violation",
                "The request conflicts with existing data.", request);
    }
}
