package kz.onlinecourses.common.error;

/**
 * The caller is authenticated but may not do this to this resource,
 * e.g. a student editing someone else's course. Mapped to 403.
 */
public class ForbiddenOperationException extends RuntimeException {

    public ForbiddenOperationException(String message) {
        super(message);
    }
}
