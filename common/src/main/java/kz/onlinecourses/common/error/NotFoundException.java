package kz.onlinecourses.common.error;

/**
 * The requested resource does not exist. Mapped to 404.
 */
public class NotFoundException extends RuntimeException {

    public NotFoundException(String message) {
        super(message);
    }

    /** Builds the standard message, e.g. {@code NotFoundException.of("Course", 42)} -> "Course 42 not found". */
    public static NotFoundException of(String resource, Object id) {
        return new NotFoundException(resource + " " + id + " not found");
    }
}
