package kz.onlinecourses.enrollment.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import kz.onlinecourses.common.error.ConflictException;
import kz.onlinecourses.common.error.ErrorHandlingAutoConfiguration;
import kz.onlinecourses.common.error.ForbiddenOperationException;
import kz.onlinecourses.common.error.NotFoundException;
import kz.onlinecourses.common.security.JwtSecurityAutoConfiguration;
import kz.onlinecourses.enrollment.application.EnrollmentSearchCriteria;
import kz.onlinecourses.enrollment.application.EnrollmentService;
import kz.onlinecourses.enrollment.client.CourseCatalogUnavailableException;
import kz.onlinecourses.enrollment.domain.Enrollment;
import kz.onlinecourses.enrollment.domain.EnrollmentStatus;
import kz.onlinecourses.enrollment.domain.Money;
import kz.onlinecourses.enrollment.mapper.EnrollmentMapperImpl;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

/**
 *
 */
@WebMvcTest(controllers = EnrollmentController.class,
        properties = "security.jwt.secret=test-secret-for-web-mvc-tests-only-0123456789")
@Import(EnrollmentMapperImpl.class)
@ImportAutoConfiguration({JwtSecurityAutoConfiguration.class, ErrorHandlingAutoConfiguration.class})
class EnrollmentControllerTest {

    private static final Long STUDENT_ID = 1L;
    private static final Long ADMIN_ID = 3L;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private EnrollmentService enrollmentService;

    private static JwtRequestPostProcessor user(Long id, String role) {
        return jwt().jwt(token -> token.subject(String.valueOf(id)))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    private static JwtRequestPostProcessor student() {
        return user(STUDENT_ID, "STUDENT");
    }

    private static JwtRequestPostProcessor admin() {
        return user(ADMIN_ID, "ADMIN");
    }

    /** An enrollment as if loaded from the database (the id is set by JPA there). */
    private static Enrollment storedEnrollment(Long id) {
        Enrollment enrollment = Enrollment.create(STUDENT_ID, 10L, Money.of("25000", "KZT"));
        ReflectionTestUtils.setField(enrollment, "id", id);
        return enrollment;
    }

    @Nested
    class Enroll {

        @Test
        void studentGets201WithLocation_studentIdFromToken() throws Exception {
            when(enrollmentService.enroll(STUDENT_ID, 10L, null)).thenReturn(storedEnrollment(42L));

            mvc.perform(post("/api/v1/enrollments").with(student())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"courseId\": 10}"))
                    .andExpect(status().isCreated())
                    .andExpect(header().string("Location", "/api/v1/enrollments/42"))
                    .andExpect(jsonPath("$.id").value(42))
                    .andExpect(jsonPath("$.studentId").value(1))
                    .andExpect(jsonPath("$.status").value("PENDING"))
                    .andExpect(jsonPath("$.price.amount").value(25000.00))
                    .andExpect(jsonPath("$.price.currency").value("KZT"));
        }

        @Test
        void withoutTokenIs401() throws Exception {
            mvc.perform(post("/api/v1/enrollments")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"courseId\": 10}"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.status").value(401));
            verifyNoInteractions(enrollmentService);
        }

        @Test
        void teacherIs403() throws Exception {
            mvc.perform(post("/api/v1/enrollments").with(user(2L, "TEACHER"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"courseId\": 10}"))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.status").value(403));
            verifyNoInteractions(enrollmentService);
        }

        @Test
        void withoutCourseIdIs400() throws Exception {
            mvc.perform(post("/api/v1/enrollments").with(student())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").value("courseId"));
            verifyNoInteractions(enrollmentService);
        }

        @Test
        void unknownCourseIs404() throws Exception {
            when(enrollmentService.enroll(STUDENT_ID, 99L, null)).thenThrow(NotFoundException.of("Course", 99L));

            mvc.perform(post("/api/v1/enrollments").with(student())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"courseId\": 99}"))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.detail").value("Course 99 not found"));
        }

        @Test
        void duplicateIs409ProblemDetail() throws Exception {
            when(enrollmentService.enroll(STUDENT_ID, 10L, null))
                    .thenThrow(new ConflictException("You already have an open enrollment in course 10"));

            mvc.perform(post("/api/v1/enrollments").with(student())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"courseId\": 10}"))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.detail").value("You already have an open enrollment in course 10"));
        }
    }

    @Nested
    class CourseServiceDown {

        @Test
        void fallbackIs503ProblemDetail() throws Exception {
            when(enrollmentService.enroll(STUDENT_ID, 10L, null))
                    .thenThrow(new CourseCatalogUnavailableException(new RuntimeException("connection refused")));

            mvc.perform(post("/api/v1/enrollments").with(student())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"courseId\": 10}"))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.status").value(503))
                    .andExpect(jsonPath("$.detail").value("Course catalog unavailable"))
                    .andExpect(jsonPath("$.timestamp").exists());
        }
    }

    @Nested
    class Read {

        @Test
        void myUsesStudentIdFromToken() throws Exception {
            when(enrollmentService.findMy(eq(STUDENT_ID), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(storedEnrollment(42L))));

            mvc.perform(get("/api/v1/enrollments/my").with(student()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[0].id").value(42));
        }

        @Test
        void strangerGets403FromService() throws Exception {
            when(enrollmentService.get(42L))
                    .thenThrow(new ForbiddenOperationException("Only the student of the enrollment or an admin can see it"));

            mvc.perform(get("/api/v1/enrollments/42").with(user(7L, "STUDENT")))
                    .andExpect(status().isForbidden());
        }

        @Test
        void unknownEnrollmentIs404() throws Exception {
            when(enrollmentService.get(404L)).thenThrow(NotFoundException.of("Enrollment", 404L));

            mvc.perform(get("/api/v1/enrollments/404").with(admin()))
                    .andExpect(status().isNotFound());
        }

        @Test
        void historyReturnsSteps() throws Exception {
            Enrollment enrollment = storedEnrollment(42L);
            enrollment.cancel("Changed my mind");
            when(enrollmentService.history(42L)).thenReturn(enrollment.getHistory());

            mvc.perform(get("/api/v1/enrollments/42/history").with(student()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].status").value("PENDING"))
                    .andExpect(jsonPath("$[1].status").value("CANCELLED"))
                    .andExpect(jsonPath("$[1].reason").value("Changed my mind"));
        }
    }

    @Nested
    class Search {

        @Test
        void adminSearchesWithFilters() throws Exception {
            when(enrollmentService.search(any(EnrollmentSearchCriteria.class), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(storedEnrollment(42L))));

            mvc.perform(get("/api/v1/enrollments").with(admin()).param("status", "PENDING").param("courseId", "10"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[0].id").value(42))
                    .andExpect(jsonPath("$.totalElements").value(1));
            verify(enrollmentService).search(eq(new EnrollmentSearchCriteria(EnrollmentStatus.PENDING, 10L)), any(Pageable.class));
        }

        @Test
        void studentCannotSearch() throws Exception {
            mvc.perform(get("/api/v1/enrollments").with(student()))
                    .andExpect(status().isForbidden());
            verifyNoInteractions(enrollmentService);
        }
    }

    @Nested
    class Cancel {

        @Test
        void returns204AndPassesReason() throws Exception {
            mvc.perform(post("/api/v1/enrollments/42/cancel").with(student())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"reason\": \"Changed my mind\"}"))
                    .andExpect(status().isNoContent());
            verify(enrollmentService).cancel(42L, "Changed my mind");
        }

        @Test
        void bodyIsOptional() throws Exception {
            mvc.perform(post("/api/v1/enrollments/42/cancel").with(admin()))
                    .andExpect(status().isNoContent());
            verify(enrollmentService).cancel(eq(42L), isNull());
        }

        @Test
        void teacherIs403() throws Exception {
            mvc.perform(post("/api/v1/enrollments/42/cancel").with(user(2L, "TEACHER")))
                    .andExpect(status().isForbidden());
            verifyNoInteractions(enrollmentService);
        }
    }
}
