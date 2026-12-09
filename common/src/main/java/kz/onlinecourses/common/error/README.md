# Errors: which exception to throw

Every servlet service (identity, course, enrollment, payment) gets the error handler
automatically from `common`, so you don't write your own `@RestControllerAdvice`.
Throw one of these exceptions and the client gets a `ProblemDetail` JSON.

| Situation | Throw | Status |
|---|---|---|
| Entity with this id does not exist | `throw NotFoundException.of("Course", id)` | 404 |
| Duplicate / state clash detected in code (email taken, already enrolled) | `new ConflictException("...")` | 409 |
| Domain rule says no (no seats left, cannot pay a cancelled enrollment) — thrown inside the aggregate | `new BusinessRuleException("...")` | 409 |
| User is logged in but it's not their resource / wrong role for this object | `new ForbiddenOperationException("...")` | 403 |
| Invalid request body or parameter | nothing: `@Valid` + Bean Validation annotations on the DTO | 400 |

Handled for you, no code needed:

| Thrown by | Status |
|---|---|
| `@Valid @RequestBody` failure, `@PathVariable @Positive Long id` failure | 400, with `errors` list |
| Malformed JSON, missing parameter, wrong type | 400 |
| Spring Security `AccessDeniedException` (e.g. `@PreAuthorize`) | 403 |
| `ObjectOptimisticLockingFailureException` (`@Version` clash) | 409 |
| `DataIntegrityViolationException` (unique / FK constraint in DB) | 409 |
| Unknown URL / wrong HTTP method | 404 / 405 |
| Anything else (a bug) | 500, stack trace only in the log |

401 (no or invalid token) is not produced here: the security filter answers it before any controller runs.

## Rules

- `detail` is shown to the client: write a clear English sentence, never SQL, ids of other users or stack traces.
- Do not catch an exception just to rethrow `RuntimeException`; let ours propagate.
- Do not put `@Validated` on a controller class: Spring 6 validates `@PathVariable` constraints itself.
  (`@Validated` switches to `ConstraintViolationException`, which would end up as 500.)
- Need a service-specific mapping? Ask the Platform lead first.

## Response example

```json
{
  "type": "urn:problem-type:validation-error",
  "title": "Validation failed",
  "status": 400,
  "detail": "Request has 1 invalid field(s)",
  "instance": "/api/v1/courses",
  "timestamp": "2026-12-09T10:15:30.123Z",
  "errors": [ { "field": "title", "message": "must not be blank" } ]
}
```
