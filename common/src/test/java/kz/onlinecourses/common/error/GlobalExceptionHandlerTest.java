package kz.onlinecourses.common.error;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

class GlobalExceptionHandlerTest {

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        // Registered in "wrong" order on purpose: @Order must still put the catch-all last.
        mockMvc = MockMvcBuilders.standaloneSetup(new TestController())
                .setControllerAdvice(new GlobalExceptionHandler(),
                        new DataAccessExceptionHandler(),
                        new SecurityExceptionHandler())
                .build();
    }

    @Test
    void notFound_returns404WithAllProblemFields() throws Exception {
        mockMvc.perform(get("/test/courses/42"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("urn:problem-type:not-found"))
                .andExpect(jsonPath("$.title").value("Resource not found"))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.detail").value("Course 42 not found"))
                .andExpect(jsonPath("$.instance").value("/test/courses/42"))
                .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    void conflict_returns409() throws Exception {
        expectProblem(get("/test/conflict"), 409, "urn:problem-type:conflict");
    }

    @Test
    void businessRule_returns409() throws Exception {
        expectProblem(get("/test/business-rule"), 409, "urn:problem-type:business-rule-violation")
                .andExpect(jsonPath("$.detail").value("No seats left"));
    }

    @Test
    void forbiddenOperation_returns403() throws Exception {
        expectProblem(get("/test/forbidden"), 403, "urn:problem-type:forbidden");
    }

    @Test
    void springSecurityAccessDenied_returns403() throws Exception {
        expectProblem(get("/test/access-denied"), 403, "urn:problem-type:forbidden");
    }

    @Test
    void optimisticLock_returns409() throws Exception {
        expectProblem(get("/test/optimistic-lock"), 409, "urn:problem-type:concurrent-update");
    }

    @Test
    void dataIntegrityViolation_returns409WithoutSqlDetails() throws Exception {
        expectProblem(get("/test/data-integrity"), 409, "urn:problem-type:data-integrity-violation")
                .andExpect(content().string(not(containsString("uk_course_title"))));
    }

    @Test
    void invalidBody_returns400WithFieldList() throws Exception {
        mockMvc.perform(post("/test/courses")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"\",\"capacity\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("urn:problem-type:validation-error"))
                .andExpect(jsonPath("$.instance").value("/test/courses"))
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.errors", hasSize(2)))
                .andExpect(jsonPath("$.errors[?(@.field == 'title')]").exists())
                .andExpect(jsonPath("$.errors[?(@.field == 'capacity')]").exists());
    }

    /**
     * With a constraint on another parameter (@Positive id), Spring validates the whole method
     * and reports the body through HandlerMethodValidationException: fields must still be named.
     */
    @Test
    void invalidBodyNextToConstrainedParameter_returns400WithFieldNames() throws Exception {
        mockMvc.perform(post("/test/courses/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"\",\"capacity\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("urn:problem-type:validation-error"))
                .andExpect(jsonPath("$.errors", hasSize(2)))
                .andExpect(jsonPath("$.errors[?(@.field == 'title')]").exists())
                .andExpect(jsonPath("$.errors[?(@.field == 'capacity')]").exists());
    }

    @Test
    void invalidPathVariable_returns400WithParameterName() throws Exception {
        expectProblem(get("/test/positive/-1"), 400, "urn:problem-type:validation-error")
                .andExpect(jsonPath("$.errors[0].field").value("id"));
    }

    @Test
    void springMvcErrors_getTimestampAndInstanceToo() throws Exception {
        mockMvc.perform(post("/test/courses").contentType(MediaType.APPLICATION_JSON).content("{broken"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.instance").value("/test/courses"))
                .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    void unexpectedException_returns500WithoutInternals() throws Exception {
        expectProblem(get("/test/boom"), 500, "urn:problem-type:internal-error")
                .andExpect(content().string(not(containsString("secret"))))
                .andExpect(content().string(not(containsString("IllegalStateException"))));
    }

    private ResultActions expectProblem(
            org.springframework.test.web.servlet.RequestBuilder request, int status, String type) throws Exception {
        return mockMvc.perform(request)
                .andExpect(status().is(status))
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(status))
                .andExpect(jsonPath("$.type").value(type))
                .andExpect(jsonPath("$.instance").exists())
                .andExpect(jsonPath("$.timestamp").exists());
    }

    record CourseRequest(@NotBlank String title, @Positive int capacity) {
    }

    @RestController
    static class TestController {

        @GetMapping("/test/courses/{id}")
        String course(@PathVariable Long id) {
            throw NotFoundException.of("Course", id);
        }

        @PostMapping("/test/courses")
        String create(@Valid @RequestBody CourseRequest request) {
            return "ok";
        }

        @PostMapping("/test/courses/{id}")
        String update(@PathVariable @Positive Long id, @Valid @RequestBody CourseRequest request) {
            return "ok";
        }

        @GetMapping("/test/positive/{id}")
        String positive(@PathVariable @Positive Long id) {
            return "ok";
        }

        @GetMapping("/test/conflict")
        String conflict() {
            throw new ConflictException("Course with this title already exists");
        }

        @GetMapping("/test/business-rule")
        String businessRule() {
            throw new BusinessRuleException("No seats left");
        }

        @GetMapping("/test/forbidden")
        String forbidden() {
            throw new ForbiddenOperationException("Only the course author can edit it");
        }

        @GetMapping("/test/access-denied")
        String accessDenied() {
            throw new AccessDeniedException("Access Denied");
        }

        @GetMapping("/test/optimistic-lock")
        String optimisticLock() {
            throw new OptimisticLockingFailureException("Row was updated by another transaction");
        }

        @GetMapping("/test/data-integrity")
        String dataIntegrity() {
            throw new DataIntegrityViolationException("duplicate key value violates constraint uk_course_title");
        }

        @GetMapping("/test/boom")
        String boom() {
            throw new IllegalStateException("secret connection string");
        }
    }
}
