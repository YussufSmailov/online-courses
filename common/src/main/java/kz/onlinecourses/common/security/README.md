# Security: how to protect your service

Every servlet service gets JWT validation from `common` automatically
(`JwtSecurityAutoConfiguration`). You do not write a `SecurityFilterChain` yourself.
Owner: Edige (Security lead). Questions and changes: ask him.

## 1. Turn it on (once per service)

`pom.xml` of your service:

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-oauth2-resource-server</artifactId>
</dependency>
<dependency>
    <groupId>org.springframework.security</groupId>
    <artifactId>spring-security-test</artifactId>
    <scope>test</scope>
</dependency>
```

`application.yml` of your service:

```yaml
security:
  jwt:
    secret: ${JWT_SECRET}
```

That's all. `JWT_SECRET` is already passed to every service in `docker-compose.yml`.
When you run from the IDE, add `JWT_SECRET` (same value as in `.env`) to the run configuration,
otherwise the service fails at startup with `security.jwt.secret is not set`.

What you get:

| Request | Result |
|---|---|
| `/actuator/health/**`, `/actuator/prometheus`, `/v3/api-docs/**`, `/swagger-ui/**` | open |
| anything else without `Authorization: Bearer <token>` | 401 ProblemDetail |
| expired token, wrong signature, wrong issuer | 401 ProblemDetail |
| valid token, but `@PreAuthorize` says no | 403 ProblemDetail |
| valid token, your code throws `ForbiddenOperationException` | 403 ProblemDetail |

The token carries `sub` (user id as a string), `email` and `roles` (`["STUDENT"]`, ...).
Roles become Spring authorities `ROLE_STUDENT`, `ROLE_TEACHER`, `ROLE_ADMIN`.

## 2. Open endpoints without a token

Declare a `PublicEndpoints` bean in your service, do not write your own filter chain:

```java
@Bean
PublicEndpoints publicCourseEndpoints() {
    return PublicEndpoints.of(HttpMethod.GET, "/api/v1/courses", "/api/v1/courses/*");
}
```

## 3. Role rules: `@PreAuthorize` on the controller method

```java
@PostMapping
@PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
public ResponseEntity<CourseResponse> create(@Valid @RequestBody CreateCourseRequest request) { ... }

@DeleteMapping("/{id}")
@PreAuthorize("hasRole('ADMIN')")
public ResponseEntity<Void> delete(@PathVariable Long id) { ... }
```

Write role names without the `ROLE_` prefix: `hasRole('ADMIN')`.
`@EnableMethodSecurity` is already on; do not add it again.

## 4. Ownership rules: `CurrentUser`

Inject `kz.onlinecourses.common.security.CurrentUser` (constructor injection):

| Method | Returns |
|---|---|
| `id()` | id of the logged-in user (`Long`, from `sub`) |
| `email()` | email from the token |
| `hasRole(Roles.TEACHER)` / `isAdmin()` | role checks |
| `isOwner(ownerId)` / `isOwnerOrAdmin(ownerId)` | ownership checks |
| `requireOwnerOrAdmin(ownerId, message)` | throws `ForbiddenOperationException` (403) |

The owner id is stored on your entity (`Course.teacherId`, `Enrollment.studentId`),
so check it in the application layer, after loading the entity:

```java
@Transactional
public Course publish(Long courseId) {
    Course course = courses.findById(courseId).orElseThrow(() -> NotFoundException.of("Course", courseId));
    currentUser.requireOwnerOrAdmin(course.getTeacherId(), "Only the course author can publish it");
    course.publish();
    return course;
}
```

When the new entity gets its owner, take the id from the token, never from the request body:

```java
Course course = Course.draft(request.title(), currentUser.id());
```

When the owner id is already in the URL, a one-line rule on the controller is enough:

```java
@GetMapping("/students/{studentId}/enrollments")
@PreAuthorize("hasRole('ADMIN') or @currentUser.isOwner(#studentId)")
public List<EnrollmentResponse> byStudent(@PathVariable Long studentId) { ... }
```

## 5. Things to remember

- Kafka listeners run without a user: do not call `CurrentUser` there; put ids into the event.
- Service-to-service REST calls (enrollment -> course) must forward the caller's
  `Authorization` header, or the target endpoint must be in `PublicEndpoints`.
- Controller tests with MockMvc: `.with(jwt().jwt(j -> j.subject("7")).authorities(new SimpleGrantedAuthority("ROLE_TEACHER")))`
  from `SecurityMockMvcRequestPostProcessors`.
- Demo users (password in the main README): `student@onlinecourses.kz`, `teacher@onlinecourses.kz`, `admin@onlinecourses.kz`.
