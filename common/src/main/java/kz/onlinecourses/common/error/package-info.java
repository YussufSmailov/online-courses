/**
 * Unified error format, shared by every servlet service. Owner: Platform lead (Zhanibek).
 *
 * <p>Services throw the exceptions from this package; {@link kz.onlinecourses.common.error.GlobalExceptionHandler}
 * turns them into RFC 9457 {@code ProblemDetail} responses. Nothing to configure: the handlers are
 * registered by {@link kz.onlinecourses.common.error.ErrorHandlingAutoConfiguration}.
 * Which exception to throw when: see README.md in this folder.
 */
package kz.onlinecourses.common.error;
