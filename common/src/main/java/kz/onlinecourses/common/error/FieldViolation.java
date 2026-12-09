package kz.onlinecourses.common.error;

/**
 * One invalid input in a 400 response: which field (or parameter) and why.
 * Serialized inside the {@code errors} array of the ProblemDetail.
 */
public record FieldViolation(String field, String message) {
}
