package kz.onlinecourses.course.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import kz.onlinecourses.common.error.BusinessRuleException;
import kz.onlinecourses.common.error.ErrorHandlingAutoConfiguration;
import kz.onlinecourses.common.error.ForbiddenOperationException;
import kz.onlinecourses.common.error.NotFoundException;
import kz.onlinecourses.common.security.JwtSecurityAutoConfiguration;
import kz.onlinecourses.course.application.CourseCommand;
import kz.onlinecourses.course.application.CourseService;
import kz.onlinecourses.course.domain.Course;
import kz.onlinecourses.course.domain.Lesson;
import kz.onlinecourses.course.domain.Money;
import kz.onlinecourses.course.mapper.CourseMapperImpl;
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

@WebMvcTest(controllers = CourseController.class,
        properties = "security.jwt.secret=test-secret-for-web-mvc-tests-only-0123456789")
@Import(CourseMapperImpl.class)
@ImportAutoConfiguration({JwtSecurityAutoConfiguration.class, ErrorHandlingAutoConfiguration.class})
class CourseControllerTest {

    private static final Long TEACHER_ID = 2L;

    private static final String VALID_COURSE = """
            {"title": "Java", "description": "Basics", "category": "programming",
             "price": {"amount": 25000, "currency": "KZT"}, "capacity": 10}
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CourseService courseService;

    private static JwtRequestPostProcessor user(Long id, String role) {
        return jwt().jwt(token -> token.subject(String.valueOf(id)))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    private static JwtRequestPostProcessor teacher() {
        return user(TEACHER_ID, "TEACHER");
    }

    private static JwtRequestPostProcessor student() {
        return user(1L, "STUDENT");
    }

    private static Course storedCourse(Long id) {
        Course course = Course.draft("Java", "Basics", "programming", TEACHER_ID, Money.of("25000", "KZT"), 10);
        ReflectionTestUtils.setField(course, "id", id);
        return course;
    }

    @Nested
    class Create {

        @Test
        void teacherCreatesCourse201WithLocation() throws Exception {
            when(courseService.create(any(CourseCommand.class))).thenReturn(storedCourse(7L));

            mvc.perform(post("/api/v1/courses").with(teacher())
                            .contentType(MediaType.APPLICATION_JSON).content(VALID_COURSE))
                    .andExpect(status().isCreated())
                    .andExpect(header().string("Location", "/api/v1/courses/7"))
                    .andExpect(jsonPath("$.id").value(7))
                    .andExpect(jsonPath("$.teacherId").value(TEACHER_ID))
                    .andExpect(jsonPath("$.status").value("DRAFT"))
                    .andExpect(jsonPath("$.availableSeats").value(10));
        }

        @Test
        void invalidBodyIs400WithFieldErrors() throws Exception {
            String invalid = """
                    {"title": "", "category": "programming",
                     "price": {"amount": -1, "currency": "kzt"}, "capacity": 0}
                    """;

            mvc.perform(post("/api/v1/courses").with(teacher())
                            .contentType(MediaType.APPLICATION_JSON).content(invalid))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400));
            verifyNoInteractions(courseService);
        }

        @Test
        void withoutTokenIs401() throws Exception {
            mvc.perform(post("/api/v1/courses")
                            .contentType(MediaType.APPLICATION_JSON).content(VALID_COURSE))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.status").value(401));
            verifyNoInteractions(courseService);
        }

        @Test
        void studentCannotCreate403() throws Exception {
            mvc.perform(post("/api/v1/courses").with(student())
                            .contentType(MediaType.APPLICATION_JSON).content(VALID_COURSE))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.status").value(403));
            verifyNoInteractions(courseService);
        }
    }

    @Nested
    class Read {

        @Test
        void anyAuthenticatedUserReadsCourse() throws Exception {
            when(courseService.get(7L)).thenReturn(storedCourse(7L));

            mvc.perform(get("/api/v1/courses/7").with(student()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.title").value("Java"));
        }

        @Test
        void readWithoutTokenIs401() throws Exception {
            mvc.perform(get("/api/v1/courses/7"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        void unknownCourseIs404() throws Exception {
            when(courseService.get(99L)).thenThrow(NotFoundException.of("Course", 99L));

            mvc.perform(get("/api/v1/courses/99").with(student()))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.status").value(404));
        }

        @Test
        void searchReturnsPage() throws Exception {
            when(courseService.search(any(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(storedCourse(7L))));

            mvc.perform(get("/api/v1/courses").param("category", "programming").with(student()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[0].id").value(7))
                    .andExpect(jsonPath("$.totalElements").value(1));
        }

        @Test
        void pageSizeOverLimitIs400() throws Exception {
            mvc.perform(get("/api/v1/courses").param("size", "1000").with(student()))
                    .andExpect(status().isBadRequest());
        }
    }

    @Nested
    class Change {

        @Test
        void notAuthorIs403() throws Exception {
            when(courseService.publish(7L)).thenThrow(new ForbiddenOperationException("Only the author"));

            mvc.perform(post("/api/v1/courses/7/publish").with(user(5L, "TEACHER")))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.status").value(403));
        }

        @Test
        void studentCannotPublish403() throws Exception {
            mvc.perform(post("/api/v1/courses/7/publish").with(student()))
                    .andExpect(status().isForbidden());
            verifyNoInteractions(courseService);
        }

        @Test
        void publishWithoutLessonsIs409() throws Exception {
            when(courseService.publish(7L))
                    .thenThrow(new BusinessRuleException("A course without lessons cannot be published"));

            mvc.perform(post("/api/v1/courses/7/publish").with(teacher()))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.status").value(409));
        }

        @Test
        void adminPublishes() throws Exception {
            when(courseService.publish(7L)).thenReturn(storedCourse(7L));

            mvc.perform(post("/api/v1/courses/7/publish").with(user(3L, "ADMIN")))
                    .andExpect(status().isOk());
        }

        @Test
        void addLesson201WithLocation() throws Exception {
            Course course = storedCourse(7L);
            Lesson lesson = course.addLesson("Intro", 45);
            ReflectionTestUtils.setField(lesson, "id", 11L);
            when(courseService.addLesson(eq(7L), eq("Intro"), eq(45))).thenReturn(lesson);

            mvc.perform(post("/api/v1/courses/7/lessons").with(teacher())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"title\": \"Intro\", \"durationMinutes\": 45}"))
                    .andExpect(status().isCreated())
                    .andExpect(header().string("Location", "/api/v1/courses/7/lessons/11"))
                    .andExpect(jsonPath("$.position").value(1));
        }

        @Test
        void removeLesson204() throws Exception {
            mvc.perform(delete("/api/v1/courses/7/lessons/11").with(teacher()))
                    .andExpect(status().isNoContent());
            verify(courseService).removeLesson(7L, 11L);
        }
    }
}
