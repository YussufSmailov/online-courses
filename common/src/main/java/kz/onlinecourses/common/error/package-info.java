/**
 * Unified error format, shared by every service. Owner: Platform lead (Zhanibek).
 *
 * <p>TODO: a {@code @RestControllerAdvice} that turns exceptions into RFC 7807
 * {@code ProblemDetail} responses (400, 401, 403, 404, 409), plus the exception
 * classes services throw (NotFoundException, ConflictException, ...).
 */
package kz.onlinecourses.common.error;
