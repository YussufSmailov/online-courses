package kz.onlinecourses.common.error;

/**
 * The request clashes with the current state of the data, e.g. a duplicate
 * (email already registered, user already enrolled). Mapped to 409.
 */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
