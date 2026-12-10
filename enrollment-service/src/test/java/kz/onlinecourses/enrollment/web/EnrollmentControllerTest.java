package kz.onlinecourses.enrollment.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import kz.onlinecourses.common.error.ConflictException;
import kz.onlinecourses.common.error.ErrorHandlingAutoConfiguration;
import kz.onlinecourses.enrollment.application.EnrollmentSearchCriteria;
import kz.onlinecourses.enrollment.application.EnrollmentService;
import kz.onlinecourses.enrollment.domain.Enrollment;
import kz.onlinecourses.enrollment.domain.EnrollmentStatus;
import kz.onlinecourses.enrollment.domain.Money;
import kz.onlinecourses.enrollment.mapper.EnrollmentMapperImpl;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Only the HTTP contract: status codes, Location, validation, JSON shape.
 * The service is a Mockito mock; the real MapStruct mapper and common's error handler are used.
 *
 * <p>@WebMvcTest loads only Spring's own web auto-configurations, so common's error handling
 * (ProblemDetail for 400/404/409) is imported explicitly, as it is in the running service.
 */
@WebMvcTest(EnrollmentController.class)
@Import(EnrollmentMapperImpl.class)
@ImportAutoConfiguration(ErrorHandlingAutoConfiguration.class)
class EnrollmentControllerTest {

    private static final Long STUDENT_ID = 1L;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private EnrollmentService enrollmentService;

    /** An enrollment as if loaded from the database (the id is set by JPA there). */
    private static Enrollment storedEnrollment(Long id) {
        Enrollment enrollment = Enrollment.create(STUDENT_ID, 10L, Money.of("25000", "KZT"));
        ReflectionTestUtils.setField(enrollment, "id", id);
        return enrollment;
    }

    @Test
    void enrollReturns201WithLocation() throws Exception {
        when(enrollmentService.enroll(STUDENT_ID, 10L)).thenReturn(storedEnrollment(42L));

        mvc.perform(post("/api/v1/enrollments")
                        .header("X-User-Id", STUDENT_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"courseId\": 10}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/v1/enrollments/42"))
                .andExpect(jsonPath("$.id").value(42))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.price.amount").value(25000.00))
                .andExpect(jsonPath("$.price.currency").value("KZT"));
    }

    @Test
    void enrollWithoutCourseIdIs400() throws Exception {
        mvc.perform(post("/api/v1/enrollments")
                        .header("X-User-Id", STUDENT_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("courseId"));
        verifyNoInteractions(enrollmentService);
    }

    @Test
    void enrollWithoutUserHeaderIs400() throws Exception {
        mvc.perform(post("/api/v1/enrollments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"courseId\": 10}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(enrollmentService);
    }

    @Test
    void duplicateEnrollmentIs409ProblemDetail() throws Exception {
        when(enrollmentService.enroll(STUDENT_ID, 10L))
                .thenThrow(new ConflictException("You already have an open enrollment in course 10"));

        mvc.perform(post("/api/v1/enrollments")
                        .header("X-User-Id", STUDENT_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"courseId\": 10}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("You already have an open enrollment in course 10"));
    }

    @Test
    void cancelReturns204AndPassesReason() throws Exception {
        mvc.perform(post("/api/v1/enrollments/42/cancel")
                        .header("X-User-Id", STUDENT_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\": \"Changed my mind\"}"))
                .andExpect(status().isNoContent());
        verify(enrollmentService).cancel(42L, "Changed my mind", STUDENT_ID);
    }

    @Test
    void cancelWithoutBodyIsAllowed() throws Exception {
        mvc.perform(post("/api/v1/enrollments/42/cancel").header("X-User-Id", STUDENT_ID))
                .andExpect(status().isNoContent());
        verify(enrollmentService).cancel(eq(42L), isNull(), eq(STUDENT_ID));
    }

    @Test
    void searchPassesFiltersAndReturnsPage() throws Exception {
        when(enrollmentService.search(any(EnrollmentSearchCriteria.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(storedEnrollment(42L))));

        mvc.perform(get("/api/v1/enrollments").param("status", "PENDING").param("courseId", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(42))
                .andExpect(jsonPath("$.totalElements").value(1));
        verify(enrollmentService).search(eq(new EnrollmentSearchCriteria(EnrollmentStatus.PENDING, 10L)), any(Pageable.class));
    }

    @Test
    void historyReturnsSteps() throws Exception {
        Enrollment enrollment = storedEnrollment(42L);
        enrollment.cancel("Changed my mind");
        when(enrollmentService.history(42L)).thenReturn(enrollment.getHistory());

        mvc.perform(get("/api/v1/enrollments/42/history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("PENDING"))
                .andExpect(jsonPath("$[1].status").value("CANCELLED"))
                .andExpect(jsonPath("$[1].reason").value("Changed my mind"));
    }
}
