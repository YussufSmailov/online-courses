package kz.onlinecourses.common.error;

/**
 * A domain rule forbids the operation, e.g. no seats left, a cancelled
 * enrollment cannot be paid. Thrown from inside the aggregate. Mapped to 409.
 */
public class BusinessRuleException extends RuntimeException {

    public BusinessRuleException(String message) {
        super(message);
    }
}
